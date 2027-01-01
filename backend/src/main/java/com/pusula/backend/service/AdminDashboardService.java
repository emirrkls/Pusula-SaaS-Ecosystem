package com.pusula.backend.service;

import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import com.pusula.backend.dto.QuotaDTO;
import lombok.Builder;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Admin dashboard service — aggregates KPIs, technician stats,
 * profit analysis, quota status, and field radar data.
 */
@Service
public class AdminDashboardService {
    private final ZoneId businessZone;
    private final ZoneId serverZone = ZoneId.systemDefault();

    private final ServiceTicketRepository ticketRepository;
    private final CurrentAccountRepository currentAccountRepository;
    private final ExpenseRepository expenseRepository;
    private final UserRepository userRepository;
    private final InventoryRepository inventoryRepository;
    private final ServiceUsedPartRepository usedPartRepository;
    private final CustomerRepository customerRepository;
    private final CompanyRepository companyRepository;
    private final FeatureService featureService;

    public AdminDashboardService(
            ServiceTicketRepository ticketRepository,
            CurrentAccountRepository currentAccountRepository,
            ExpenseRepository expenseRepository,
            UserRepository userRepository,
            InventoryRepository inventoryRepository,
            ServiceUsedPartRepository usedPartRepository,
            CustomerRepository customerRepository,
            CompanyRepository companyRepository,
            FeatureService featureService,
            @Value("${app.business.timezone:Europe/Istanbul}") String businessTimezone) {
        this.ticketRepository = ticketRepository;
        this.currentAccountRepository = currentAccountRepository;
        this.expenseRepository = expenseRepository;
        this.userRepository = userRepository;
        this.inventoryRepository = inventoryRepository;
        this.usedPartRepository = usedPartRepository;
        this.customerRepository = customerRepository;
        this.companyRepository = companyRepository;
        this.featureService = featureService;
        this.businessZone = ZoneId.of(businessTimezone);
    }

    // ═══════════════════════════════════════════════════
    //  1. DASHBOARD KPIs
    // ═══════════════════════════════════════════════════

    @Data
    @Builder
    public static class DashboardKPIs {
        private BigDecimal monthlyRevenue;
        private BigDecimal outstandingDebt;
        private BigDecimal netProfit;
        private BigDecimal profitMargin; // percentage
        private int activeTickets;
        private int completedThisMonth;
        private BigDecimal inventoryValue;
        private int openedToday;
        private int closedToday;
        private int pendingNow;
    }

    public DashboardKPIs getDashboardKPIs(Long companyId) {
        LocalDate businessToday = LocalDate.now(businessZone);
        LocalDate monthStart = businessToday.withDayOfMonth(1);
        LocalDate monthEnd = businessToday;

        List<ServiceTicket> tickets = ticketRepository.findByCompanyId(companyId);

        // Profit KPIs use sales at completion time. Cash collection remains a
        // separate FinanceService concern.
        List<ServiceTicket> completedSalesThisMonth = tickets.stream()
                .filter(t -> ServiceTicket.TicketStatus.COMPLETED.equals(t.getStatus()))
                .filter(t -> !t.isCurrentAccountPayment())
                .filter(t -> t.getEffectiveCompletedAt() != null)
                .filter(t -> {
                    LocalDate completionDate = t.getEffectiveCompletedAt().toLocalDate();
                    return !completionDate.isBefore(monthStart) && !completionDate.isAfter(monthEnd);
                })
                .collect(Collectors.toList());

        BigDecimal ticketRevenueThisMonth = completedSalesThisMonth.stream()
                .map(ServiceTicket::getEffectiveInvoiceTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal partsCostThisMonth = completedSalesThisMonth.stream()
                .filter(ServiceTicket::usesStructuredPricing)
                .map(this::calculateTicketPartsCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<Expense> monthExpenses = expenseRepository
                .findByCompanyIdAndDateBetween(companyId, monthStart, monthEnd);

        BigDecimal deviceSaleIncome = monthExpenses.stream()
                .filter(e -> ExpenseCategory.DEVICE_SALE.equals(e.getCategory()))
                .map(e -> e.getAmount().negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal monthlyExpenseOnly = monthExpenses.stream()
                .filter(e -> !ExpenseCategory.DEVICE_SALE.equals(e.getCategory()))
                .map(Expense::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .add(partsCostThisMonth);

        BigDecimal monthlyRevenue = ticketRevenueThisMonth.add(deviceSaleIncome);
        BigDecimal netProfit = monthlyRevenue.subtract(monthlyExpenseOnly);

        // Profit margin
        BigDecimal profitMargin = BigDecimal.ZERO;
        if (monthlyRevenue.compareTo(BigDecimal.ZERO) > 0) {
            profitMargin = netProfit.multiply(BigDecimal.valueOf(100))
                    .divide(monthlyRevenue, 1, RoundingMode.HALF_UP);
        }

        // Outstanding debt
        BigDecimal outstandingDebt = currentAccountRepository.findByCompanyId(companyId).stream()
                .map(ca -> ca.getBalance() != null ? ca.getBalance() : BigDecimal.ZERO)
                .filter(b -> b.compareTo(BigDecimal.ZERO) > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Active tickets
        int activeTickets = (int) tickets.stream()
                .filter(t -> t.getStatus() != ServiceTicket.TicketStatus.COMPLETED
                        && t.getStatus() != ServiceTicket.TicketStatus.CANCELLED)
                .count();

        int completedThisMonth = (int) tickets.stream()
                .filter(t -> ServiceTicket.TicketStatus.COMPLETED.equals(t.getStatus()))
                .filter(t -> !t.isCurrentAccountPayment())
                .filter(t -> isDateOnOrAfter(t.getEffectiveCompletedAt(), monthStart))
                .count();

        int openedToday = (int) tickets.stream()
                .filter(t -> !t.isCurrentAccountPayment())
                .filter(t -> isBusinessDateEquals(t.getCreatedAt(), businessToday))
                .count();

        int closedToday = (int) tickets.stream()
                .filter(t -> t.getStatus() == ServiceTicket.TicketStatus.COMPLETED
                        || t.getStatus() == ServiceTicket.TicketStatus.CANCELLED)
                .filter(t -> !t.isCurrentAccountPayment())
                .filter(t -> isDateEquals(t.getEffectiveCompletedAt(), businessToday))
                .count();

        int pendingNow = (int) tickets.stream()
                .filter(t -> t.getAssignedTechnicianId() == null)
                .filter(t -> t.getStatus() == ServiceTicket.TicketStatus.PENDING)
                .count();

        // Inventory value
        BigDecimal inventoryValue = inventoryRepository.findByCompanyId(companyId).stream()
                .filter(i -> i.getBuyPrice() != null && i.getQuantity() != null)
                .map(i -> i.getBuyPrice().multiply(i.getQuantity()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return DashboardKPIs.builder()
                .monthlyRevenue(monthlyRevenue)
                .outstandingDebt(outstandingDebt)
                .netProfit(netProfit)
                .profitMargin(profitMargin)
                .activeTickets(activeTickets)
                .completedThisMonth(completedThisMonth)
                .inventoryValue(inventoryValue)
                .openedToday(openedToday)
                .closedToday(closedToday)
                .pendingNow(pendingNow)
                .build();
    }

    // ═══════════════════════════════════════════════════
    //  2. TECHNICIAN STATS
    // ═══════════════════════════════════════════════════

    @Data
    @Builder
    public static class TechnicianStatDTO {
        private Long userId;
        private String fullName;
        private int completedToday;
        private int completedThisMonth;
        private BigDecimal collectedToday;
        private BigDecimal collectedThisMonth;
        private int activeTickets;
        private String lastLocation; // coordinates from last completed ticket's customer
    }

    public List<TechnicianStatDTO> getTechnicianStats(Long companyId) {
        List<User> technicians = userRepository.findByCompanyId(companyId).stream()
                .filter(u -> "TECHNICIAN".equals(u.getRole()))
                .collect(Collectors.toList());

        List<ServiceTicket> allTickets = ticketRepository.findByCompanyId(companyId);
        LocalDate businessToday = LocalDate.now(businessZone);
        LocalDate monthStart = businessToday.withDayOfMonth(1);

        return technicians.stream().map(tech -> {
            List<ServiceTicket> myTickets = allTickets.stream()
                    .filter(t -> tech.getId().equals(t.getAssignedTechnicianId()))
                    .collect(Collectors.toList());

            // Completed today
            long completedToday = myTickets.stream()
                    .filter(t -> ServiceTicket.TicketStatus.COMPLETED.equals(t.getStatus()))
                    .filter(t -> !t.isCurrentAccountPayment())
                    .filter(t -> isDateEquals(t.getEffectiveCompletedAt(), businessToday))
                    .count();

            // Completed this month
            long completedMonth = myTickets.stream()
                    .filter(t -> ServiceTicket.TicketStatus.COMPLETED.equals(t.getStatus()))
                    .filter(t -> !t.isCurrentAccountPayment())
                    .filter(t -> isDateOnOrAfter(t.getEffectiveCompletedAt(), monthStart))
                    .count();

            // Collections today
            BigDecimal collectedToday = myTickets.stream()
                    .filter(t -> ServiceTicket.TicketStatus.COMPLETED.equals(t.getStatus()))
                    .filter(t -> businessToday.equals(t.getEffectiveCollectionDate()))
                    .map(t -> t.getCollectedAmount() != null ? t.getCollectedAmount() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            // Collections this month
            BigDecimal collectedMonth = myTickets.stream()
                    .filter(t -> ServiceTicket.TicketStatus.COMPLETED.equals(t.getStatus()))
                    .filter(t -> t.getEffectiveCollectionDate() != null
                            && !t.getEffectiveCollectionDate().isBefore(monthStart))
                    .map(t -> t.getCollectedAmount() != null ? t.getCollectedAmount() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            // Active tickets
            int active = (int) myTickets.stream()
                    .filter(t -> t.getStatus() != ServiceTicket.TicketStatus.COMPLETED
                            && t.getStatus() != ServiceTicket.TicketStatus.CANCELLED)
                    .count();

            // Last location — from last completed ticket's customer
            String lastLocation = myTickets.stream()
                    .filter(t -> ServiceTicket.TicketStatus.COMPLETED.equals(t.getStatus()))
                    .filter(t -> !t.isCurrentAccountPayment())
                    .max(Comparator.comparing(t -> t.getEffectiveCompletedAt() != null
                            ? t.getEffectiveCompletedAt() : LocalDateTime.MIN))
                    .flatMap(t -> customerRepository.findById(t.getCustomerId()))
                    .map(Customer::getCoordinates)
                    .orElse(null);

            return TechnicianStatDTO.builder()
                    .userId(tech.getId())
                    .fullName(tech.getFullName())
                    .completedToday((int) completedToday)
                    .completedThisMonth((int) completedMonth)
                    .collectedToday(collectedToday)
                    .collectedThisMonth(collectedMonth)
                    .activeTickets(active)
                    .lastLocation(lastLocation)
                    .build();
        }).collect(Collectors.toList());
    }

    private LocalDate toBusinessDate(LocalDateTime dateTime) {
        if (dateTime == null) return null;
        return dateTime.atZone(serverZone).withZoneSameInstant(businessZone).toLocalDate();
    }

    private boolean isBusinessDateEquals(LocalDateTime dateTime, LocalDate date) {
        LocalDate businessDate = toBusinessDate(dateTime);
        return businessDate != null && businessDate.equals(date);
    }

    private boolean isDateEquals(LocalDateTime dateTime, LocalDate date) {
        return dateTime != null && dateTime.toLocalDate().equals(date);
    }

    private boolean isDateOnOrAfter(LocalDateTime dateTime, LocalDate date) {
        return dateTime != null && !dateTime.toLocalDate().isBefore(date);
    }

    // ═══════════════════════════════════════════════════
    //  3. PROFIT ANALYSIS
    // ═══════════════════════════════════════════════════

    @Data
    @Builder
    public static class ProfitAnalysis {
        private BigDecimal totalCostOfGoodsSold;
        private BigDecimal totalRevenueFromParts;
        private BigDecimal grossProfit;
        private BigDecimal grossMarginPercent;
        private List<PartProfitDTO> topProfitableParts;
    }

    @Data
    @Builder
    public static class PartProfitDTO {
        private String partName;
        private BigDecimal buyPrice;
        private BigDecimal sellPrice;
        private BigDecimal quantitySold;
        private BigDecimal totalProfit;
        private BigDecimal marginPercent;
    }

    private BigDecimal calculateTicketPartsCost(ServiceTicket ticket) {
        return usedPartRepository.findByServiceTicketId(ticket.getId()).stream()
                .map(
                        part -> {
                            BigDecimal unitCost = part.getBuyingPriceSnapshot();
                            if (unitCost == null && part.getInventory() != null) {
                                unitCost = part.getInventory().getBuyPrice();
                            }
                            BigDecimal quantity =
                                    part.getQuantityUsed() != null
                                            ? part.getQuantityUsed()
                                            : BigDecimal.ZERO;
                            return (unitCost != null ? unitCost : BigDecimal.ZERO)
                                    .multiply(quantity);
                        })
                .reduce(
                        ticket.getQuotePlan() == null
                                ? BigDecimal.ZERO
                                : ticket.getQuotePlan().cost(),
                        BigDecimal::add);
    }

    public ProfitAnalysis getProfitAnalysis(Long companyId) {
        // Get all used parts from completed tickets
        List<ServiceTicket> completedTickets = ticketRepository.findByCompanyId(companyId).stream()
                .filter(t -> ServiceTicket.TicketStatus.COMPLETED.equals(t.getStatus()))
                .filter(t -> !t.isCurrentAccountPayment())
                .collect(Collectors.toList());

        BigDecimal totalCOGS = BigDecimal.ZERO;
        BigDecimal totalRevenue = BigDecimal.ZERO;
        Map<Long, PartProfitAccumulator> partProfits = new HashMap<>();

        for (ServiceTicket ticket : completedTickets) {
            var plan = ticket.getQuotePlan();
            if (plan != null) {
                BigDecimal gross = plan.total(false).add(plan.total(true));
                for (var l : plan.lines()) {
                    if ("LABOR".equals(l.kind()) || l.used() == null || l.used() == 0) continue;
                    BigDecimal qty = BigDecimal.valueOf(l.used());
                    BigDecimal cost = l.unitCost().multiply(qty);
                    BigDecimal revenue = plan.amount(l.key());
                    if (ticket.getPaymentMethod()
                                    == com.pusula.backend.entity.PaymentMethod.WARRANTY
                            && ticket.getBillingParty() == null) revenue = BigDecimal.ZERO;
                    else if (gross.signum() > 0)
                        revenue =
                                revenue.subtract(
                                                plan.effectiveDiscount()
                                                        .multiply(revenue)
                                                        .divide(gross, 2, RoundingMode.HALF_UP))
                                        .max(BigDecimal.ZERO);
                    totalCOGS = totalCOGS.add(cost);
                    totalRevenue = totalRevenue.add(revenue);
                    // Keep the device and spare-part catalog ID spaces distinct.
                    long catalogKey = "DEVICE".equals(l.kind()) ? -l.sourceId() : l.sourceId();
                    var unitSell = revenue.divide(qty, 4, RoundingMode.HALF_UP);
                    partProfits
                            .computeIfAbsent(
                                    catalogKey,
                                    k ->
                                            new PartProfitAccumulator(
                                                    l.description(), l.unitCost(), unitSell))
                            .addSale(qty, revenue.subtract(cost));
                }
            }
            List<ServiceUsedPart> parts = usedPartRepository.findByServiceTicketId(ticket.getId());
            for (ServiceUsedPart part : parts) {
                Inventory inv = part.getInventory();
                if (inv == null) continue;

                BigDecimal buyPrice = part.getBuyingPriceSnapshot() != null
                        ? part.getBuyingPriceSnapshot()
                        : (inv.getBuyPrice() != null ? inv.getBuyPrice() : BigDecimal.ZERO);
                BigDecimal sellPrice = part.getSellingPriceSnapshot() != null
                        ? part.getSellingPriceSnapshot() : BigDecimal.ZERO;
                BigDecimal qty = part.getQuantityUsed();

                BigDecimal cost = buyPrice.multiply(qty);
                BigDecimal revenue = sellPrice.multiply(qty);

                totalCOGS = totalCOGS.add(cost);
                totalRevenue = totalRevenue.add(revenue);

                partProfits.computeIfAbsent(inv.getId(), k -> new PartProfitAccumulator(inv.getPartName(), buyPrice, sellPrice))
                        .addSale(qty, revenue.subtract(cost));
            }
        }

        BigDecimal grossProfit = totalRevenue.subtract(totalCOGS);
        BigDecimal grossMargin = totalRevenue.compareTo(BigDecimal.ZERO) > 0
                ? grossProfit.multiply(BigDecimal.valueOf(100)).divide(totalRevenue, 1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        // Top 10 most profitable parts
        List<PartProfitDTO> topParts = partProfits.values().stream()
                .sorted((a, b) -> b.totalProfit.compareTo(a.totalProfit))
                .limit(10)
                .map(acc -> PartProfitDTO.builder()
                        .partName(acc.partName)
                        .buyPrice(acc.buyPrice)
                        .sellPrice(acc.sellPrice)
                        .quantitySold(acc.totalQty)
                        .totalProfit(acc.totalProfit)
                        .marginPercent(acc.sellPrice.compareTo(BigDecimal.ZERO) > 0
                                ? acc.sellPrice.subtract(acc.buyPrice).multiply(BigDecimal.valueOf(100))
                                        .divide(acc.sellPrice, 1, RoundingMode.HALF_UP)
                                : BigDecimal.ZERO)
                        .build())
                .collect(Collectors.toList());

        return ProfitAnalysis.builder()
                .totalCostOfGoodsSold(totalCOGS)
                .totalRevenueFromParts(totalRevenue)
                .grossProfit(grossProfit)
                .grossMarginPercent(grossMargin)
                .topProfitableParts(topParts)
                .build();
    }

    // Helper class for accumulating part profits
    private static class PartProfitAccumulator {
        String partName;
        BigDecimal buyPrice;
        BigDecimal sellPrice;
        BigDecimal totalQty = BigDecimal.ZERO;
        BigDecimal totalProfit = BigDecimal.ZERO;

        PartProfitAccumulator(String partName, BigDecimal buyPrice, BigDecimal sellPrice) {
            this.partName = partName;
            this.buyPrice = buyPrice;
            this.sellPrice = sellPrice;
        }

        void addSale(BigDecimal qty, BigDecimal profit) {
            this.totalQty = this.totalQty.add(qty);
            this.totalProfit = this.totalProfit.add(profit);
        }
    }

    // ═══════════════════════════════════════════════════
    //  4. QUOTA STATUS
    // ═══════════════════════════════════════════════════

    @Data
    @Builder
    public static class QuotaStatus {
        private String planName;
        private List<QuotaItemDTO> quotas;
    }

    @Data
    @Builder
    public static class QuotaItemDTO {
        private String featureKey;
        private String featureLabel;
        private long currentUsage;
        private long limit; // -1 = unlimited
        private double usagePercent;
    }

    public QuotaStatus getQuotaStatus(Long companyId) {
        QuotaDTO quota = featureService.getQuota(companyId);
        List<QuotaItemDTO> quotas =
                List.of(
                        quotaItem(
                                "COMPANY_ADMINS",
                                quota.getCurrentCompanyAdmins(),
                                quota.getMaxCompanyAdmins()),
                        quotaItem(
                                "TECHNICIANS",
                                quota.getCurrentTechnicians(),
                                quota.getMaxTechnicians()),
                        quotaItem(
                                "CUSTOMERS", quota.getCurrentCustomers(), quota.getMaxCustomers()),
                        quotaItem(
                                "TICKETS",
                                quota.getCurrentMonthlyTickets(),
                                quota.getMaxMonthlyTickets()),
                        quotaItem(
                                "PROPOSALS",
                                quota.getCurrentMonthlyProposals(),
                                quota.getMaxMonthlyProposals()),
                        quotaItem(
                                "INVENTORY",
                                quota.getCurrentInventoryItems(),
                                quota.getMaxInventoryItems()),
                        quotaItem("VEHICLES", quota.getCurrentVehicles(), quota.getMaxVehicles()),
                        quotaItem(
                                "COMMERCIAL_DEVICES",
                                quota.getCurrentCommercialDevices(),
                                quota.getMaxCommercialDevices()),
                        quotaItem(
                                "STORAGE", quota.getCurrentStorageMb(), quota.getStorageLimitMb()));
        String planName = companyRepository.findById(companyId)
                .map(company -> CompanyAccessPolicy.effectivePlan(company).name())
                .orElse("UNKNOWN");
        return QuotaStatus.builder()
                .planName(planName)
                .quotas(quotas)
                .build();
    }

    private QuotaItemDTO quotaItem(String key, long current, long limit) {
        double percentage = limit > 0 ? (double) current / limit * 100.0 : 0.0;
        return QuotaItemDTO.builder()
                .featureKey(key)
                .featureLabel(getFeatureLabel(key))
                .currentUsage(current)
                .limit(limit)
                .usagePercent(Math.min(percentage, 100.0))
                .build();
    }

    private String getFeatureLabel(String key) {
        return switch (key) {
            case "COMPANY_ADMINS" -> "Şirket yöneticisi";
            case "TICKETS" -> "Aylık servis fişi";
            case "TECHNICIANS" -> "Aktif teknisyen";
            case "INVENTORY" -> "Envanter kalemi";
            case "CUSTOMERS" -> "Müşteri";
            case "PROPOSALS" -> "Aylık teklif";
            case "VEHICLES" -> "Aktif araç";
            case "COMMERCIAL_DEVICES" -> "Ticari cihaz";
            case "STORAGE" -> "Depolama (MB)";
            case "MAX_TICKETS" -> "Servis Fişi";
            case "MAX_TECHNICIANS" -> "Teknisyen";
            case "MAX_INVENTORY" -> "Stok Kalemi";
            case "MAX_CUSTOMERS" -> "Müşteri";
            default -> key;
        };
    }

    // ═══════════════════════════════════════════════════
    //  5. FIELD RADAR
    // ═══════════════════════════════════════════════════

    @Data
    @Builder
    public static class FieldPin {
        private Long technicianId;
        private String technicianName;
        private String coordinates; // "lat,lon"
        private String customerName;
        private String ticketStatus;
        private Long ticketId;
    }

    public List<FieldPin> getFieldRadarPins(Long companyId) {
        List<ServiceTicket> activeTickets = ticketRepository.findByCompanyId(companyId).stream()
                .filter(t -> t.getStatus() != ServiceTicket.TicketStatus.CANCELLED)
                .filter(t -> t.getAssignedTechnicianId() != null)
                .filter(t -> t.getCustomerId() != null)
                .collect(Collectors.toList());

        // Group by technician — show latest ticket location
        Map<Long, ServiceTicket> latestByTech = new LinkedHashMap<>();
        for (ServiceTicket ticket : activeTickets) {
            latestByTech.merge(ticket.getAssignedTechnicianId(), ticket,
                    (existing, incoming) -> {
                        if (incoming.getUpdatedAt() != null && existing.getUpdatedAt() != null
                                && incoming.getUpdatedAt().isAfter(existing.getUpdatedAt())) {
                            return incoming;
                        }
                        return existing;
                    });
        }

        List<FieldPin> pins = new ArrayList<>();
        for (var entry : latestByTech.entrySet()) {
            ServiceTicket ticket = entry.getValue();
            Optional<Customer> customer = customerRepository.findById(ticket.getCustomerId());
            Optional<User> technician = userRepository.findById(entry.getKey());

            if (customer.isPresent() && customer.get().getCoordinates() != null) {
                pins.add(FieldPin.builder()
                        .technicianId(entry.getKey())
                        .technicianName(technician.map(User::getFullName).orElse("Bilinmeyen"))
                        .coordinates(customer.get().getCoordinates())
                        .customerName(customer.get().getName())
                        .ticketStatus(ticket.getStatus().name())
                        .ticketId(ticket.getId())
                        .build());
            }
        }

        return pins;
    }

    // ═══════════════════════════════════════════════════
    //  6. BULK PRICE UPDATE
    // ═══════════════════════════════════════════════════

    @Data
    public static class PriceUpdateDTO {
        private Long inventoryId;
        private BigDecimal buyPrice;
        private BigDecimal sellPrice;
    }

    public int bulkUpdatePrices(Long companyId, List<PriceUpdateDTO> updates) {
        int count = 0;
        for (PriceUpdateDTO update : updates) {
            Optional<Inventory> opt = inventoryRepository.findById(update.getInventoryId());
            if (opt.isPresent() && opt.get().getCompanyId().equals(companyId)) {
                Inventory inv = opt.get();
                if (update.getBuyPrice() != null) inv.setBuyPrice(update.getBuyPrice());
                if (update.getSellPrice() != null) inv.setSellPrice(update.getSellPrice());
                inventoryRepository.save(inv);
                count++;
            }
        }
        return count;
    }
}
