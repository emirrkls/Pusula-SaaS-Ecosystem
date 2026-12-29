package com.pusula.backend.service;

import com.pusula.backend.annotation.CheckQuota;
import com.pusula.backend.dto.ProposalDTO;
import com.pusula.backend.dto.ProposalItemDTO;
import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class ProposalService {

    private final QuoteStockService quoteStock;
    private final ProposalRepository proposalRepository;
    private final ProposalItemRepository proposalItemRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final ServiceTicketRepository serviceTicketRepository;
    private final InventoryRepository inventoryRepository;
    private final ServiceUsedPartRepository usedParts;
    private final FeatureService featureService;

    public ProposalService(
            ProposalRepository proposalRepository,
            ProposalItemRepository proposalItemRepository,
            CustomerRepository customerRepository,
            UserRepository userRepository,
            ServiceTicketRepository serviceTicketRepository,
            InventoryRepository inventoryRepository,
            ServiceUsedPartRepository usedParts,
            QuoteStockService quoteStock,
            FeatureService featureService) {
        this.proposalRepository = proposalRepository;
        this.proposalItemRepository = proposalItemRepository;
        this.customerRepository = customerRepository;
        this.userRepository = userRepository;
        this.serviceTicketRepository = serviceTicketRepository;
        this.inventoryRepository = inventoryRepository;
        this.usedParts = usedParts;
        this.quoteStock = quoteStock;
        this.featureService = featureService;
    }

    public List<String> recentServices(Long companyId) {
        return proposalItemRepository.recentServices(
                companyId, org.springframework.data.domain.PageRequest.of(0, 100));
    }

    @Transactional(readOnly = true)
    public List<ProposalDTO> getAllByCompany(Long companyId) {
        return proposalRepository.findByCompanyId(companyId).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ProposalDTO getById(Long id, Long companyId) {
        return proposalRepository.findByIdAndCompanyId(id, companyId)
                .map(this::mapToDTO)
                .orElse(null);
    }

    @Transactional
    @CheckQuota("PROPOSALS")
    public ProposalDTO create(ProposalDTO dto) {
        User currentUser = getCurrentUser();
        validateCustomerOwnership(dto.getCustomerId(), currentUser.getCompanyId());

        Proposal proposal = new Proposal();
        proposal.setCompanyId(currentUser.getCompanyId());
        proposal.setCustomerId(dto.getCustomerId());
        // The authenticated user is the authoritative proposal preparer. Clients
        // must not be able to select another tenant's signature by sending an ID.
        proposal.setPreparedById(currentUser.getId());
        proposal.setStatus(Proposal.ProposalStatus.DRAFT);
        proposal.setValidUntil(dto.getValidUntil());
        proposal.setNote(dto.getNote());
        proposal.setTitle(dto.getTitle());
        proposal.setTaxRate(dto.getTaxRate() != null ? dto.getTaxRate() : new BigDecimal("20"));
        proposal.setDiscount(dto.getDiscount() != null ? dto.getDiscount() : BigDecimal.ZERO);

        Proposal saved = proposalRepository.save(proposal);

        // Save items
        if (dto.getItems() != null) {
            for (ProposalItemDTO itemDto : dto.getItems()) {
                ProposalItem item = buildItem(saved, currentUser.getCompanyId(), itemDto, null);
                saved.getItems().add(proposalItemRepository.save(item));
            }
        }

        // Recalculate total
        recalculateTotal(saved);
        featureService.incrementUsage(currentUser.getCompanyId(), "PROPOSALS");

        return mapToDTO(proposalRepository.save(saved));
    }

    @Transactional
    public ProposalDTO update(Long id, Long companyId, ProposalDTO dto) {
        Proposal proposal = proposalRepository.findByIdAndCompanyIdForUpdate(id, companyId)
                .orElseThrow(() -> new RuntimeException("Teklif bulunamadı"));
        if (proposal.getGeneratedServiceTicketId() != null)
            throw new IllegalStateException("Fişe dönüştürülmüş teklif değiştirilemez.");
        if (proposal.getItems().stream().anyMatch(it -> it.getLineKind() != null)
                && (dto.getItems() == null
                        || dto.getItems().isEmpty()
                        || dto.getItems().stream().anyMatch(it -> it.getLineKind() == null)))
            throw new IllegalArgumentException(
                    "Bu teklifi düzenlemek için kalem türlerini destekleyen sürümden tüm satırları"
                        + " eşleştirin.");
        validateCustomerOwnership(dto.getCustomerId(), companyId);

        Proposal.ProposalStatus oldStatus = proposal.getStatus();
        Proposal.ProposalStatus newStatus = parseStatus(dto.getStatus());
        validateStatusTransition(oldStatus, newStatus);
        boolean shouldCreateTicket = (newStatus == Proposal.ProposalStatus.APPROVED)
                && (oldStatus != Proposal.ProposalStatus.APPROVED);

        proposal.setCustomerId(dto.getCustomerId());
        // Keep authorship immutable when clients omit preparedById on update.
        // Legacy proposals without an author are attributed to the user repairing
        // the record so future PDFs can resolve the correct stored signature.
        if (proposal.getPreparedById() == null) {
            proposal.setPreparedById(getCurrentUser().getId());
        }
        proposal.setStatus(newStatus);
        proposal.setValidUntil(dto.getValidUntil());
        proposal.setNote(dto.getNote());
        proposal.setTitle(dto.getTitle());
        proposal.setTaxRate(dto.getTaxRate());
        proposal.setDiscount(dto.getDiscount());

        // Only reuse prices from this tenant's own proposal, never from an arbitrary row ID.
        Map<Long, ProposalItem> previous = new java.util.HashMap<>();
        for (var line : proposal.getItems()) {
            if (line.getId() != null) previous.put(line.getId(), line);
        }
        proposalItemRepository.deleteAll(proposal.getItems());
        proposal.getItems().clear();

        if (dto.getItems() != null) {
            for (ProposalItemDTO itemDto : dto.getItems()) {
                ProposalItem item = buildItem(proposal, proposal.getCompanyId(), itemDto, previous.get(itemDto.getId()));
                proposal.getItems().add(proposalItemRepository.save(item));
            }
        }

        recalculateTotal(proposal);
        Proposal saved = proposalRepository.save(proposal);

        // Auto-create service ticket when status changes to APPROVED (same as "işe
        // dönüştür")
        if (shouldCreateTicket) {
            createServiceTicketFromProposal(saved);
        }

        return mapToDTO(saved);
    }

    /**
     * Creates a service ticket from an approved proposal.
     * Shared logic between convertToJob() and update() when status changes to
     * APPROVED.
     */
    private void createServiceTicketFromProposal(Proposal proposal) {
        if (proposal.getGeneratedServiceTicketId() != null) {
            throw new IllegalStateException("Teklif daha önce servis fişine dönüştürülmüş.");
        }
        featureService.checkQuota(proposal.getCompanyId(), "TICKETS");

        if (proposal.getItems().isEmpty())
            throw new IllegalArgumentException("Teklifte en az bir kalem olmalı.");
        // Persisted line shape is the compatibility contract. Never infer a billable
        // service/device from free text, or downgrade a partially typed document.
        boolean legacy = proposal.getItems().stream().allMatch(item ->
                item.getLineKind() == null && item.getDeviceId() == null
                        && (item.getWarrantyMonths() == null || item.getWarrantyMonths() == 0)
                        && item.getWarrantyProvider() == null);
        ServiceTicket ticket = new ServiceTicket();
        ticket.setCompanyId(proposal.getCompanyId());
        ticket.setCustomerId(proposal.getCustomerId());
        ticket.setDescription(
                "Teklif #"
                        + proposal.getId()
                        + (proposal.getTitle() == null ? "" : " — " + proposal.getTitle()));
        ticket.setNotes(proposal.getNote());
        ticket.setStatus(ServiceTicket.TicketStatus.PENDING);
        ticket.setScheduledDate(LocalDateTime.now());
        ticket.setCollectedAmount(BigDecimal.ZERO);
        Map<Long, Inventory> legacyStock = Map.of();
        if (legacy) {
            legacyStock = consumeLegacyStock(proposal);
            var description = new StringBuilder("Teklif #").append(proposal.getId()).append('\n');
            for (var item : proposal.getItems()) {
                description.append("• ").append(item.getDescription())
                        .append(" (").append(item.getQuantity()).append(" adet)\n");
            }
            ticket.setDescription(description.toString());
        } else {
            ticket.setQuotePlan(quoteStock.reserve(proposal));
        }
        ServiceTicket savedTicket = serviceTicketRepository.save(ticket);
        if (legacy) {
            for (var item : proposal.getItems()) {
                if (item.getInventoryId() == null) continue;
                Inventory part = legacyStock.get(item.getInventoryId());
                usedParts.save(ServiceUsedPart.builder()
                        .companyId(proposal.getCompanyId()).serviceTicket(savedTicket).inventory(part)
                        .quantityUsed(BigDecimal.valueOf(item.getQuantity())).unitOfMeasure(part.getUnitOfMeasure())
                        .sellingPriceSnapshot(item.getUnitPrice()).buyingPriceSnapshot(item.getUnitCost()).build());
            }
        }
        proposal.setGeneratedServiceTicketId(savedTicket.getId());
        proposalRepository.save(proposal);
        featureService.incrementUsage(proposal.getCompanyId(), "TICKETS");
    }

    /** Same used-part contract as the released clients; caller holds the proposal lock. */
    private Map<Long, Inventory> consumeLegacyStock(Proposal proposal) {
        Map<Long, BigDecimal> required = new TreeMap<>();
        for (var item : proposal.getItems()) {
            if (item.getQuantity() == null || item.getQuantity() <= 0)
                throw new IllegalArgumentException("Teklif kaleminin miktarı geçersiz.");
            if (item.getInventoryId() != null)
                required.merge(item.getInventoryId(), BigDecimal.valueOf(item.getQuantity()), BigDecimal::add);
        }
        Map<Long, Inventory> stocks = new TreeMap<>();
        for (var entry : required.entrySet()) {
            var part = inventoryRepository.findByIdAndCompanyIdForUpdate(entry.getKey(), proposal.getCompanyId())
                    .orElseThrow(() -> new IllegalArgumentException("Teklifteki envanter ürünü bulunamadı."));
            if (part.getQuantity() == null || part.getQuantity().compareTo(entry.getValue()) < 0)
                throw new IllegalArgumentException(part.getPartName() + " için stok yetersiz.");
            stocks.put(entry.getKey(), part);
        }
        // All are managed entities in the same transaction: verify *all* rows first.
        required.forEach((id, quantity) -> {
            var part = stocks.get(id);
            part.setQuantity(part.getQuantity().subtract(quantity));
        });
        return stocks;
    }

    @Transactional
    public void delete(Long id, Long companyId) {
        proposalRepository.delete(getOwnedProposal(id, companyId));
    }

    @Transactional
    public ProposalDTO convertToJob(Long id, Long companyId) {
        Proposal proposal =
                proposalRepository
                        .findByIdAndCompanyIdForUpdate(id, companyId)
                        .orElseThrow(
                                () ->
                                        new RuntimeException(
                                                "Teklif bulunamadı veya erişim reddedildi."));

        if (proposal.getStatus() == Proposal.ProposalStatus.APPROVED) {
            if (proposal.getGeneratedServiceTicketId() != null) return mapToDTO(proposal);
            throw new RuntimeException("Onaylı teklifin fiş bağlantısı eksik.");
        }
        if (proposal.getStatus() == Proposal.ProposalStatus.REJECTED) {
            throw new RuntimeException("Reddedilen teklif işe dönüştürülemez");
        }

        proposal.setStatus(Proposal.ProposalStatus.APPROVED);
        proposalRepository.save(proposal);

        // Create service ticket using shared helper
        createServiceTicketFromProposal(proposal);

        return mapToDTO(proposal);
    }

    private void recalculateTotal(Proposal proposal) {
        BigDecimal subtotal = proposal.getItems().stream()
                .map(ProposalItem::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal taxRate =
                proposal.getTaxRate() != null ? proposal.getTaxRate() : new BigDecimal("20");
        BigDecimal discount = proposal.getDiscount() != null ? proposal.getDiscount() : BigDecimal.ZERO;

        BigDecimal taxAmount = subtotal.multiply(taxRate).movePointLeft(2).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(taxAmount).subtract(discount);

        proposal.setTotalPrice(total);
    }

    private ProposalDTO mapToDTO(Proposal proposal) {
        String customerName = customerRepository.findById(proposal.getCustomerId())
                .map(Customer::getName)
                .orElse("Unknown");

        String preparedByName = null;
        if (proposal.getPreparedById() != null) {
            preparedByName = userRepository.findById(proposal.getPreparedById())
                    .map(User::getFullName)
                    .orElse("Unknown");
        }

        // Calculate subtotal and tax
        BigDecimal subtotal = proposal.getItems().stream()
                .map(ProposalItem::getTotalPrice)
                .filter(p -> p != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal taxRate =
                proposal.getTaxRate() != null ? proposal.getTaxRate() : new BigDecimal("20");
        BigDecimal taxAmount = subtotal.multiply(taxRate).movePointLeft(2).setScale(2, java.math.RoundingMode.HALF_UP);

        boolean includeCosts = !proposal.getItems().isEmpty() && isAdmin();
        List<ProposalItemDTO> items =
                proposal.getItems().stream()
                        .map(
                                item ->
                                        ProposalItemDTO.builder()
                                                .id(item.getId())
                                                .lineKind(item.getLineKind())
                                                .deviceId(item.getDeviceId())
                                                .warrantyMonths(item.getWarrantyMonths())
                                                .warrantyProvider(item.getWarrantyProvider())
                                                .inventoryId(item.getInventoryId())
                                                .description(item.getDescription())
                                                .quantity(item.getQuantity())
                                                .unitCost(
                                                        includeCosts
                                                                ? item.getUnitCost()
                                                                : null) // Filter for non-admins
                                                .unitPrice(item.getUnitPrice())
                                                .unitFx(item.getUnitFx())
                                                .costFx(includeCosts ? item.getCostFx() : null)
                                                .totalPrice(item.getTotalPrice())
                                                .build())
                        .collect(Collectors.toList());

        return ProposalDTO.builder()
                .id(proposal.getId())
                .companyId(proposal.getCompanyId())
                .customerId(proposal.getCustomerId())
                .customerName(customerName)
                .preparedById(proposal.getPreparedById())
                .preparedByName(preparedByName)
                .status(proposal.getStatus().name())
                .validUntil(proposal.getValidUntil())
                .note(proposal.getNote())
                .title(proposal.getTitle())
                .taxRate(proposal.getTaxRate())
                .discount(proposal.getDiscount())
                .subtotal(subtotal)
                .taxAmount(taxAmount)
                .totalPrice(proposal.getTotalPrice())
                .generatedServiceTicketId(proposal.getGeneratedServiceTicketId())
                .items(items)
                .build();
    }

    private ProposalItem buildItem(Proposal proposal, Long companyId, ProposalItemDTO dto, ProposalItem previous) {
        if (dto.getQuantity() == null || dto.getQuantity() <= 0) {
            throw new RuntimeException("Teklif kalemi adedi sıfırdan büyük olmalıdır");
        }

        ProposalItem item = new ProposalItem();
        item.setProposal(proposal);
        item.setCompanyId(companyId);
        item.setQuantity(dto.getQuantity());
        item.setInventoryId(dto.getInventoryId());

        String kind = dto.getLineKind();
        if (dto.getUnitFx() != null && !"DEVICE".equals(kind))
            throw new IllegalArgumentException("Döviz bilgisi yalnızca cihaz kaleminde kullanılabilir.");
        int months = java.util.Objects.requireNonNullElse(dto.getWarrantyMonths(), 0);
        if (months < 0
                || months > 600
                || (months > 0
                        && !java.util.Set.of("SERVICE", "MANUFACTURER")
                                .contains(
                                        java.util.Objects.toString(dto.getWarrantyProvider(), ""))))
            throw new IllegalArgumentException("Garanti süresi veya sağlayıcısı geçersiz.");
        if (kind != null
                && (!java.util.Set.of("DEVICE", "PART", "LABOR").contains(kind)
                        || "PART".equals(kind) != (dto.getInventoryId() != null)
                        || "DEVICE".equals(kind) != (dto.getDeviceId() != null)))
            throw new IllegalArgumentException("Kalem türü ve seçilen kayıt uyuşmuyor.");
        if (kind == null && (dto.getDeviceId() != null || months > 0))
            throw new IllegalArgumentException("Kalem türü eksik.");
        item.setLineKind(kind);
        item.setDeviceId(dto.getDeviceId());
        item.setWarrantyMonths(months);
        item.setWarrantyProvider(months == 0 ? null : dto.getWarrantyProvider());
        BigDecimal unitPrice = dto.getUnitPrice();
        if (dto.getInventoryId() != null) {
            Inventory inventory = inventoryRepository.findByIdAndCompanyId(dto.getInventoryId(), companyId)
                    .orElseThrow(() -> new RuntimeException("Seçilen envanter ürünü bulunamadı"));
            item.setDescription(inventory.getPartName());
            item.setUnitCost(defaultMoney(inventory.getBuyPrice()));
            if (unitPrice == null) {
                unitPrice = defaultMoney(inventory.getSellPrice());
            }
        } else {
            if ("DEVICE".equals(kind)) {
                var device = quoteStock.device(companyId, dto.getDeviceId());
                item.setDescription(device.getBrand() + " " + device.getModel());
                boolean sameDevice = previous != null && dto.getDeviceId().equals(previous.getDeviceId());
                item.setUnitCost(sameDevice ? previous.getUnitCost() : defaultMoney(device.getBuyingPrice()));
                item.setCostFx(sameDevice ? previous.getCostFx() : device.getBuyingFx());
                if (unitPrice == null) {
                    unitPrice = dto.getUnitFx() != null ? dto.getUnitFx().toTry()
                            : sameDevice ? previous.getUnitPrice() : defaultMoney(device.getSellingPrice());
                }
                // Older clients submit only TRY. Preserve an existing snapshot, or inherit the
                // catalog currency on a new, non-negotiated line. Never reinterpret a TRY override.
                var fallback = sameDevice ? previous.getUnitFx()
                        : unitPrice.compareTo(defaultMoney(device.getSellingPrice())) == 0 ? device.getSellingFx() : null;
                item.setUnitFx(FxPrice.resolve(dto.getUnitFx(), unitPrice, fallback));
            } else {
            if (dto.getDescription() == null || dto.getDescription().isBlank()) {
                throw new RuntimeException("Teklif kalemi açıklaması boş olamaz");
            }
            item.setDescription(dto.getDescription().trim());
            item.setUnitCost(defaultMoney(dto.getUnitCost()));
            }
        }

        if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new RuntimeException("Teklif kalemi fiyatı negatif olamaz");
        }
        item.setUnitPrice(unitPrice);
        item.setTotalPrice(unitPrice.multiply(BigDecimal.valueOf(dto.getQuantity())));
        return item;
    }

    private BigDecimal defaultMoney(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private boolean isAdmin() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByUsername(username).orElse(null);
        return user != null && ("COMPANY_ADMIN".equals(user.getRole()) || "SUPER_ADMIN".equals(user.getRole()));
    }

    private User getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    private Proposal getOwnedProposal(Long id, Long companyId) {
        return proposalRepository.findByIdAndCompanyId(id, companyId)
                .orElseThrow(() -> new RuntimeException("Teklif bulunamadı"));
    }

    private void validateCustomerOwnership(Long customerId, Long companyId) {
        if (customerId == null || customerRepository.findByIdAndCompanyId(customerId, companyId).isEmpty()) {
            throw new RuntimeException("Müşteri bulunamadı");
        }
    }

    private Proposal.ProposalStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            throw new RuntimeException("Teklif durumu boş olamaz");
        }
        try {
            return Proposal.ProposalStatus.valueOf(status);
        } catch (IllegalArgumentException e) {
            throw new RuntimeException("Geçersiz teklif durumu: " + status);
        }
    }

    private void validateStatusTransition(Proposal.ProposalStatus oldStatus, Proposal.ProposalStatus newStatus) {
        if (oldStatus == newStatus) {
            return;
        }
        switch (oldStatus) {
            case DRAFT:
                if (newStatus == Proposal.ProposalStatus.SENT || newStatus == Proposal.ProposalStatus.REJECTED) return;
                break;
            case SENT:
                if (newStatus == Proposal.ProposalStatus.APPROVED || newStatus == Proposal.ProposalStatus.REJECTED) return;
                break;
            case APPROVED:
            case REJECTED:
                break;
        }
        throw new RuntimeException(
                "Durum geçişine izin verilmiyor: " + oldStatus + " -> " + newStatus);
    }
}
