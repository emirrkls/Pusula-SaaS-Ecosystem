package com.pusula.backend.network;

import com.pusula.backend.dto.ServiceTicketDTO;
import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import com.pusula.backend.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Real network, ticket, receivable, timeline and notification persistence; no mocked create/close.
 */
@DataJpaTest(
        showSql = false,
        properties = {
            "spring.flyway.enabled=false",
            "spring.jpa.hibernate.ddl-auto=create-drop",
            "spring.sql.init.mode=never"
        })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = NetworkTicketLifecycleIntegrationTest.Application.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class NetworkTicketLifecycleIntegrationTest {
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackages = {"com.pusula.backend.entity", "com.pusula.backend.network"})
    @EnableJpaRepositories(
            basePackages = {"com.pusula.backend.repository", "com.pusula.backend.network"})
    @Import({
        ServiceNetworkService.class,
        ServiceTicketService.class,
        NetworkTicketListener.class,
        AdminNotificationService.class,
        CurrentAccountLedgerService.class,
        ProposalService.class,
        QuoteStockService.class
    })
    static class Application {
        @Bean PasswordEncoder encoder(){return new BCryptPasswordEncoder(4);} }
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () ->
                        System.getenv()
                                .getOrDefault(
                                        "NETWORK_TEST_JDBC_URL",
                                        "jdbc:h2:mem:network_lifecycle;DB_CLOSE_DELAY=-1"));
        registry.add(
                "spring.datasource.username",
                () -> System.getenv().getOrDefault("NETWORK_TEST_DB_USER", "sa"));
        registry.add("spring.datasource.password",()->"");
        registry.add(
                "spring.datasource.driver-class-name",
                () ->
                        System.getenv("NETWORK_TEST_JDBC_URL") == null
                                ? "org.h2.Driver"
                                : "org.postgresql.Driver");
        registry.add(
                "spring.jpa.properties.hibernate.dialect",
                () ->
                        System.getenv("NETWORK_TEST_JDBC_URL") == null
                                ? "org.hibernate.dialect.H2Dialect"
                                : "org.hibernate.dialect.PostgreSQLDialect");
    }
    @Autowired ServiceNetworkService network;
    @Autowired ServiceTicketService ticketService;
    @Autowired CompanyRepository companies;
    @Autowired UserRepository users;
    @Autowired ServiceTicketRepository tickets;
    @Autowired CustomerRepository customers;
    @Autowired CurrentAccountRepository accounts;
    @Autowired CurrentAccountTransactionRepository ledger;
    @Autowired NotificationRepository notifications;
    @Autowired NetworkPolicyRepository policies;
    @MockBean FeatureService features;
    @Autowired ProposalService proposals;
    @Autowired ServiceUsedPartRepository usedParts;
    @Autowired CommercialDeviceRepository devices;
    @Autowired InventoryRepository inventory;
    @MockBean AuditLogService audit;
    @MockBean WhatsAppNotificationService whatsapp; // No external messages in tests.
    @MockBean FileUploadService files;
    @MockBean UploadUrlSigner signer;
    @MockBean FinanceService finance; // Daily aggregate reconciliation is verified as a boundary call.
    Company parent,child;
    User parentAdmin,childAdmin,technician;
    NetworkDtos.Order sent;
    LocalDate day=LocalDate.now(ZoneId.of("Europe/Istanbul")).minusDays(2);

    @BeforeEach void setup() {
        parent=company("Parent");child=company("Child");
        parentAdmin = user(parent, "COMPANY_ADMIN");
        childAdmin = user(child, "COMPANY_ADMIN");
        technician = user(child, "TECHNICIAN");
        NetworkPolicy policy=new NetworkPolicy();policy.setCompanyId(parent.getId());policy.setEnabled(true);policy.setMaxMembers(10);policy.setMaxMonthlyOrders(100);policies.saveAndFlush(policy);
        login(parentAdmin);
        var member = network.invite(new NetworkDtos.Invite(child.getOrgCode(), "Ege"));
        login(childAdmin);network.decideInvite(member.id(),true);
        login(parentAdmin);
        sent =
                network.dispatch(
                        new NetworkDtos.Dispatch(
                                member.id(),
                                UUID.randomUUID().toString(),
                                "Service job",
                                "Customer",
                                "05550000000",
                                "Address",
                                "Private instruction",
                                day.atTime(10, 0),
                                day.atTime(12, 0)));
        login(childAdmin);
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}

    private static BigDecimal n(String v) {
        return new BigDecimal(v);
    }

    private com.pusula.backend.dto.ProposalDTO quote(int available) {
        var customer =
                customers.saveAndFlush(
                        Customer.builder()
                                .name("Garanti test")
                                .address("İzmir test montajı")
                                .companyId(child.getId())
                                .build());
        var device =
                devices.saveAndFlush(
                        CommercialDevice.builder()
                                .companyId(child.getId())
                                .brand("Test")
                                .model("Filtre")
                                .buyingPrice(n("80"))
                                .sellingPrice(n("100"))
                                .quantity(available)
                                .build());
        var part =
                inventory.saveAndFlush(
                        Inventory.builder()
                                .companyId(child.getId())
                                .partName("Pompa")
                                .buyPrice(n("20"))
                                .sellPrice(n("30"))
                                .quantity(4)
                                .criticalLevel(0)
                                .build());
        var dto =
                com.pusula.backend.dto.ProposalDTO.builder()
                        .customerId(customer.getId())
                        .taxRate(n("20"))
                        .discount(n("10"))
                        .title("Montaj")
                        .items(
                                java.util.List.of(
                                        com.pusula.backend.dto.ProposalItemDTO.builder()
                                                .lineKind("DEVICE")
                                                .deviceId(device.getId())
                                                .quantity(2)
                                                .warrantyMonths(24)
                                                .warrantyProvider("MANUFACTURER")
                                                .build(),
                                        com.pusula.backend.dto.ProposalItemDTO.builder()
                                                .lineKind("PART")
                                                .inventoryId(part.getId())
                                                .quantity(1)
                                                .warrantyMonths(6)
                                                .warrantyProvider("SERVICE")
                                                .build(),
                                        com.pusula.backend.dto.ProposalItemDTO.builder()
                                                .lineKind("LABOR")
                                                .description("Kurulum")
                                                .unitPrice(n("50"))
                                                .quantity(1)
                                                .build()))
                        .build();
        return proposals.create(dto);
    }

    @Test
    void quoteReservationPartialDeliveryAndWarrantyAreOneTransaction() {
        var q = quote(3);
        var id = proposals.convertToJob(q.getId(), child.getId()).getGeneratedServiceTicketId();
        assertEquals(
                id, proposals.convertToJob(q.getId(), child.getId()).getGeneratedServiceTicketId());
        var dev = q.getItems().get(0);
        var part = q.getItems().get(1);
        var labor = q.getItems().get(2);
        assertEquals(1, devices.findById(dev.getDeviceId()).orElseThrow().getQuantity());
        assertThrows(
                IllegalStateException.class,
                () ->
                        ticketService.completeService(
                                id, BigDecimal.ZERO, BigDecimal.ZERO, PaymentMethod.CASH, null));
        login(parentAdmin);
        assertThrows(
                RuntimeException.class,
                () -> ticketService.confirmLine(id, dev.getId(), 1, "A", false));
        login(technician);
        assertThrows(
                org.springframework.security.access.AccessDeniedException.class,
                () -> ticketService.confirmLine(id, dev.getId(), 1, "A", false));
        login(childAdmin);
        ticketService.confirmLine(id, dev.getId(), 1, "A", false);
        ticketService.confirmLine(id, dev.getId(), 1, "A", false);
        ticketService.confirmLine(id, part.getId(), 1, "", true);
        var ready = ticketService.confirmLine(id, labor.getId(), 1, "", false);
        assertEquals(0, n("120").compareTo(ready.getQuotePartsTotal()));
        assertEquals(0, n("60").compareTo(ready.getLaborFee()));
        assertTrue(ready.getQuoteLines().stream().allMatch(l -> l.startDate() == null));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        ticketService.completeService(
                                id,
                                n("170"),
                                n("60"),
                                PaymentMethod.CASH,
                                null,
                                null,
                                null,
                                null,
                                "AMOUNT",
                                n("0"),
                                n("120")));
        var closed =
                ticketService.completeService(
                        id,
                        n("170"),
                        n("60"),
                        PaymentMethod.CASH,
                        null,
                        null,
                        null,
                        null,
                        "AMOUNT",
                        n("10"),
                        n("120"));
        assertEquals(0, n("170").compareTo(closed.getInvoiceTotal()));
        assertEquals(2, devices.findById(dev.getDeviceId()).orElseThrow().getQuantity());
        var history = ticketService.getCustomerTickets(q.getCustomerId());
        assertEquals(
                2,
                history.get(0).getQuoteLines().stream().filter(l -> l.endDate() != null).count());
        assertThrows(
                IllegalStateException.class,
                () ->
                        ticketService.completeService(
                                id, n("170"), n("60"), PaymentMethod.CASH, null));
        var key = UUID.randomUUID();
        ticketService.recordWarranty(id, key, "PART", "Ek parça", "S-2", "SERVICE", 12);
        assertEquals(
                1,
                ticketService
                        .recordWarranty(id, key, "PART", "Ek parça", "S-2", "SERVICE", 12)
                        .getRecordedWarranties()
                        .size());
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        ticketService.recordWarranty(
                                id, UUID.randomUUID(), "DEVICE", "X", "A", "SERVICE", 12));
        assertEquals(2, devices.findById(dev.getDeviceId()).orElseThrow().getQuantity());
        assertTrue(
                ledger.findAll().stream().noneMatch(e -> child.getId().equals(e.getCompanyId())));
        var card =
                ticketService.getTicketById(id).getWarrantyCards().stream()
                        .filter(w -> "A".equals(w.serial()))
                        .findFirst()
                        .orElseThrow();
        assertTrue(card.active());
        assertEquals("İzmir test montajı", card.location());
        var req = UUID.randomUUID();
        var claim = ticketService.openWarrantyClaim(id, card.ref(), req);
        assertEquals(claim.getId(), ticketService.openWarrantyClaim(id, card.ref(), req).getId());
        assertEquals(
                claim.getId(),
                ticketService.openWarrantyClaim(id, card.ref(), UUID.randomUUID()).getId());
        assertEquals(id, claim.getParentTicketId());
        assertTrue(claim.isWarrantyCall());
        assertEquals(0, claim.getCollectedAmount().signum());
        assertNull(claim.getInvoiceTotal());
        assertEquals(ServiceTicket.TicketStatus.PENDING, claim.getStatus());
        assertThrows(
                IllegalStateException.class,
                () -> ticketService.openWarrantyClaim(id, "other", req));
        login(parentAdmin);
        assertThrows(
                IllegalArgumentException.class,
                () -> ticketService.openWarrantyClaim(id, card.ref(), req));
    }

    @Test
    void concurrentRetriesShareTheTicketAndReserveStockOnce() throws Exception {
        var q = quote(4);
        var gate = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Long> convert =
                    () -> {
                        login(childAdmin);
                        try {
                            gate.await();
                            return proposals
                                    .convertToJob(q.getId(), child.getId())
                                    .getGeneratedServiceTicketId();
                        } finally {
                            SecurityContextHolder.clearContext();
                        }
                    };
            var first = pool.submit(convert);
            var second = pool.submit(convert);
            gate.countDown();
            assertEquals(
                    first.get(10, java.util.concurrent.TimeUnit.SECONDS),
                    second.get(10, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(
                    2,
                    devices.findById(q.getItems().get(0).getDeviceId())
                            .orElseThrow()
                            .getQuantity());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aShortageInTheSecondCatalogRollsBackFirstReservation() {
        var q = quote(4);
        var p = inventory.findById(q.getItems().get(1).getInventoryId()).orElseThrow();
        p.setQuantity(0);
        inventory.saveAndFlush(p);
        var d = q.getItems().get(0).getDeviceId();
        assertThrows(
                IllegalArgumentException.class,
                () -> proposals.convertToJob(q.getId(), child.getId()));
        assertEquals(4, devices.findById(d).orElseThrow().getQuantity());
        assertNull(proposals.getById(q.getId(), child.getId()).getGeneratedServiceTicketId());
    }

    @Test
    void priceAndTermsAreSnapshotsAndForeignCatalogIdsAreRejected() {
        var q = quote(4);
        var device = devices.findById(q.getItems().get(0).getDeviceId()).orElseThrow();
        device.setSellingPrice(n("999"));
        devices.saveAndFlush(device);
        var id = proposals.convertToJob(q.getId(), child.getId()).getGeneratedServiceTicketId();
        var t = ticketService.confirmLine(id, q.getItems().get(0).getId(), 1, "A", false);
        assertEquals(0, n("120").compareTo(t.getQuotePartsTotal()));
        login(parentAdmin);
        var mine =
                customers.saveAndFlush(
                        Customer.builder().name("Other").companyId(parent.getId()).build());
        q.setCustomerId(mine.getId());
        assertThrows(IllegalArgumentException.class, () -> proposals.create(q));
    }

    @Test
    void legacyFreeTextConvertsWithoutBillingOrNewClientUsageConfirmation() {
        var q = quote(3);
        var old =
                com.pusula.backend.dto.ProposalItemDTO.builder()
                        .description("Ürün / açıklama")
                        .quantity(1)
                        .unitPrice(n("10"))
                        .build();
        q.setItems(java.util.List.of(old));
        var historic = proposals.create(q);
        var id = proposals.convertToJob(historic.getId(), child.getId()).getGeneratedServiceTicketId();
        var t = tickets.findById(id).orElseThrow();
        assertNull(t.getQuotePlan());
        assertTrue(t.getDescription().contains("Ürün / açıklama"));
        assertTrue(usedParts.findByServiceTicketId(id).isEmpty());
        var closed = ticketService.completeService(id, n("0"), n("0"), PaymentMethod.CASH, null);
        assertEquals(0, closed.getInvoiceTotal().compareTo(n("0")));
        assertEquals(id, proposals.convertToJob(historic.getId(), child.getId()).getGeneratedServiceTicketId());
    }

    @Test
    void legacyApprovalKeepsQuotedPartPriceAndConsumesRepeatedStockOnlyOnce() {
        var q = quote(3);
        var inventoryId = q.getItems().stream().filter(i -> "PART".equals(i.getLineKind())).findFirst().orElseThrow().getInventoryId();
        var part = com.pusula.backend.dto.ProposalItemDTO.builder().inventoryId(inventoryId)
                .quantity(1).unitPrice(n("7")).build();
        var note = com.pusula.backend.dto.ProposalItemDTO.builder().description("Serbest satır")
                .quantity(1).unitPrice(n("999")).build();
        q.setItems(java.util.List.of(part, part, note));
        var saved = proposals.create(q);
        saved.setStatus("SENT");
        saved = proposals.update(saved.getId(), child.getId(), saved);
        saved.setStatus("APPROVED");
        var id = proposals.update(saved.getId(), child.getId(), saved).getGeneratedServiceTicketId();
        assertEquals(id, proposals.convertToJob(saved.getId(), child.getId()).getGeneratedServiceTicketId());
        var lines = usedParts.findByServiceTicketId(id);
        assertEquals(2, lines.size());
        assertTrue(lines.stream().allMatch(i -> i.getSellingPriceSnapshot().compareTo(n("7")) == 0));
        assertNull(tickets.findById(id).orElseThrow().getQuotePlan());
        var closed = ticketService.completeService(id, n("14"), n("0"), PaymentMethod.CASH, null);
        assertEquals(0, closed.getInvoiceTotal().compareTo(n("14")));
        assertEquals(0, inventory.findById(inventoryId).orElseThrow().getQuantity().compareTo(n("2")));
    }

    @Test
    void mixedUnknownLineDoesNotFallBackToLegacyOrCreateAService() {
        var q = quote(3);
        var part = q.getItems().stream().filter(i -> "PART".equals(i.getLineKind())).findFirst().orElseThrow();
        var old = com.pusula.backend.dto.ProposalItemDTO.builder().description("Belirsiz metin")
                .quantity(1).unitPrice(n("10")).build();
        q.setItems(java.util.List.of(part,old));
        var historic = proposals.create(q);
        assertThrows(
                IllegalArgumentException.class,
                () -> proposals.convertToJob(historic.getId(), child.getId()));
        assertNull(
                proposals.getById(historic.getId(), child.getId()).getGeneratedServiceTicketId());
        assertEquals(0, inventory.findById(part.getInventoryId()).orElseThrow().getQuantity().compareTo(n("4")));
    }

    @Test
    void emptyLegacyEditCannotEraseTypedLinesAndInsufficientLegacyStockRollsBack() {
        var typed = quote(3);
        var id = typed.getId();
        var stockId = typed.getItems().stream().filter(i -> "PART".equals(i.getLineKind())).findFirst().orElseThrow().getInventoryId();
        typed.setItems(java.util.List.of());
        assertThrows(IllegalArgumentException.class, () -> proposals.update(id, child.getId(), typed));
        assertEquals(3, proposals.getById(id, child.getId()).getItems().size());
        var part = com.pusula.backend.dto.ProposalItemDTO.builder().inventoryId(stockId)
                .quantity(3).unitPrice(n("7")).build();
        typed.setItems(java.util.List.of(part,part));
        var old = proposals.create(typed);
        assertThrows(IllegalArgumentException.class, () -> proposals.convertToJob(old.getId(), child.getId()));
        assertEquals("DRAFT",proposals.getById(old.getId(), child.getId()).getStatus());
        assertNull(proposals.getById(old.getId(), child.getId()).getGeneratedServiceTicketId());
        assertEquals(0, inventory.findById(stockId).orElseThrow().getQuantity().compareTo(n("4")));
    }

    @Test
    void stockShortageAndCancellationLeaveNoPhantomDelivery() {
        var q = quote(1);
        assertThrows(
                IllegalArgumentException.class,
                () -> proposals.convertToJob(q.getId(), child.getId()));
        assertNull(proposals.getById(q.getId(), child.getId()).getGeneratedServiceTicketId());
        var enough = quote(4);
        var id =
                proposals.convertToJob(enough.getId(), child.getId()).getGeneratedServiceTicketId();
        var item = enough.getItems().get(0);
        ticketService.confirmLine(id, item.getId(), 1, "A", false);
        ticketService.cancelService(id);
        assertEquals(4, devices.findById(item.getDeviceId()).orElseThrow().getQuantity());
        assertThrows(IllegalStateException.class, () -> ticketService.cancelService(id));
        assertTrue(
                ticketService.getTicketById(id).getQuoteLines().stream()
                        .noneMatch(l -> l.endDate() != null));
    }

    @Test void acceptedJobUsesRealTicketLifecycleAndPostsReceivableOnlyInChildCompany() {
        var accepted=network.accept(sent.id(),new NetworkDtos.Accept(null,technician.getId()));
        Long ticketId=accepted.acceptedTicketId();
        assertEquals("ASSIGNED",accepted.ticketStatus());
        assertEquals(ticketId,network.accept(sent.id(),new NetworkDtos.Accept(null,null)).acceptedTicketId());
        assertEquals(1,customers.countByCompanyId(child.getId()));

        login(technician);
        ServiceTicketDTO progress=new ServiceTicketDTO();progress.setStatus(ServiceTicket.TicketStatus.IN_PROGRESS);
        progress.setNotes("Private technician note");ticketService.updateTicket(ticketId,progress);
        login(childAdmin);
        ServiceTicketDTO completed =
                ticketService.completeService(
                        ticketId,
                        new BigDecimal("500"),
                        new BigDecimal("800"),
                        PaymentMethod.CASH,
                        day.plusDays(1));
        assertEquals(ServiceTicket.TicketStatus.COMPLETED,completed.getStatus());
        ServiceTicket stored=tickets.findById(ticketId).orElseThrow();
        assertEquals(0,new BigDecimal("800").compareTo(stored.getInvoiceTotal()));
        assertEquals(0,new BigDecimal("500").compareTo(stored.getCollectedAmount()));
        assertEquals(0,new BigDecimal("300").compareTo(stored.getOutstandingAmount()));
        assertEquals(day.plusDays(1),stored.getCollectionDate());
        assertTrue(stored.getTechnicianPrivateNote().contains("Private instruction"));
        var account=accounts.findByCustomerIdAndCompanyId(stored.getCustomerId(),child.getId()).orElseThrow();
        assertEquals(0,new BigDecimal("300").compareTo(account.getBalance()));
        var transactions=ledger.findByCurrentAccountIdAndCompanyIdOrderByEffectiveDateAscCreatedAtAscIdAsc(account.getId(),child.getId());
        assertEquals(1,transactions.size());assertEquals(day.plusDays(1),transactions.get(0).getEffectiveDate());
        assertEquals(ticketId,transactions.get(0).getSourceId());
        verify(finance).reconcileClosedDay(child.getId(),day.plusDays(1));
        assertTrue(tickets.findAll().stream().noneMatch(t->parent.getId().equals(t.getCompanyId())));
        assertTrue(accounts.findAll().stream().noneMatch(a->parent.getId().equals(a.getCompanyId())));

        login(parentAdmin);var summary=network.getOrder(sent.id());
        assertEquals("COMPLETED", summary.ticketStatus());
        assertEquals(day.plusDays(1),summary.completedAt().toLocalDate());
        var history=network.history(sent.id(),0).items();
        assertEquals(2,history.stream().filter(e->e.action().equals("PROGRESS")).count());
        assertFalse(history.toString().contains("Private technician note"));
        assertTrue(
                notifications
                        .findTop100ByCompanyIdAndUserIdOrderByCreatedAtDesc(
                                parent.getId(), parentAdmin.getId())
                        .stream()
                        .anyMatch(
                                n ->
                                        "NETWORK_ORDER".equals(n.getReferenceType())
                                                && sent.id().equals(n.getReferenceId())
                                                && n.getMessage().contains("Tamamlandı")));
        assertThrows(RuntimeException.class,()->ticketService.completeService(ticketId,BigDecimal.ZERO,PaymentMethod.CASH,null));
        login(childAdmin);assertThrows(IllegalStateException.class,()->ticketService.completeService(ticketId,BigDecimal.ZERO,PaymentMethod.CASH,null));
        assertEquals(1,ledger.findByCurrentAccountIdAndCompanyIdOrderByEffectiveDateAscCreatedAtAscIdAsc(account.getId(),child.getId()).size());
    }

    @Test void realCompletionFailureRollsBackTicketReceivableAndNetworkProgress() {
        var accepted=network.accept(sent.id(),new NetworkDtos.Accept(null,null));
        doThrow(new IllegalStateException("Reconciliation failed"))
                .when(finance)
                .reconcileClosedDay(child.getId(), day);
        assertThrows(
                IllegalStateException.class,
                () ->
                        ticketService.completeService(
                                accepted.acceptedTicketId(),
                                BigDecimal.ZERO,
                                new BigDecimal("800"),
                                PaymentMethod.CURRENT_ACCOUNT,
                                day));
        assertEquals(ServiceTicket.TicketStatus.PENDING,tickets.findById(accepted.acceptedTicketId()).orElseThrow().getStatus());
        assertTrue(accounts.findAll().stream().noneMatch(a->child.getId().equals(a.getCompanyId())));
        assertTrue(ledger.findAll().stream().noneMatch(t->child.getId().equals(t.getCompanyId())));
        assertEquals(
                0,
                network.history(sent.id(), 0).items().stream()
                        .filter(e -> e.action().equals("PROGRESS"))
                        .count());
    }

    private Company company(String name){Company c=new Company();c.setName(name);c.setOrgCode(UUID.randomUUID().toString().substring(0,16));
        c.setSubscriptionStatus("ACTIVE");
        return companies.saveAndFlush(c);}
    private User user(Company c,String role){
        return users.saveAndFlush(
                User.builder()
                        .companyId(c.getId())
                        .username(UUID.randomUUID().toString())
                        .passwordHash("test-only")
                        .role(role)
                        .fullName(role)
                        .build());
    }
    private void login(User user){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,null,user.getAuthorities()));}
}
