package com.pusula.backend.service;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.pusula.backend.dto.MonthlySummaryDTO;
import com.pusula.backend.entity.Customer;
import com.pusula.backend.entity.Inventory;
import com.pusula.backend.entity.Expense;
import com.pusula.backend.entity.ExpenseCategory;
import com.pusula.backend.entity.ExpenseTreatment;
import com.pusula.backend.entity.FinancialTransaction;
import com.pusula.backend.entity.PaymentMethod;
import com.pusula.backend.entity.ServiceTicket;
import com.pusula.backend.entity.ServiceUsedPart;
import com.pusula.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceStructuredPricingTest {
    @Mock ServiceTicketRepository ticketRepository;
    @Mock CustomerRepository customerRepository;
    @Mock CompanyRepository companyRepository;
    @Mock DailyClosingRepository dailyClosingRepository;
    @Mock ExpenseRepository expenseRepository;
    @Mock UserRepository userRepository;
    @Mock ServiceUsedPartRepository usedPartRepository;
    @Mock ProposalRepository proposalRepository;
    @Mock ServiceTicketNoteRepository serviceTicketNoteRepository;
    @Mock FinancialTransactionRepository financialTransactionRepository;
    @Mock RetailSaleRepository retailSaleRepository;

    private ReportService service;

    @BeforeEach
    void setUp() {
        service = new ReportService(ticketRepository, customerRepository, companyRepository,
                dailyClosingRepository, expenseRepository, userRepository, usedPartRepository,
                proposalRepository, serviceTicketNoteRepository, financialTransactionRepository, retailSaleRepository);
    }

    @Test
    void proposalShowsAgreedDeviceCurrencyAndLiraButNeverCost() throws Exception {
        var p = new com.pusula.backend.entity.Proposal();
        p.setId(88L); p.setCustomerId(4L); p.setCompanyId(3L);
        p.setTitle("Klima ve montaj teklifi");
        var device = new com.pusula.backend.entity.ProposalItem();
        device.setDescription("Örnek Klima 18.000 BTU"); device.setQuantity(2);
        device.setLineKind("DEVICE");
        device.setUnitFx(new com.pusula.backend.entity.FxPrice("EUR", new BigDecimal("870.50"), new BigDecimal("42.125")));
        device.setCostFx(new com.pusula.backend.entity.FxPrice("USD", new BigDecimal("615"), new BigDecimal("39.12")));
        device.setUnitCost(device.getCostFx().toTry());
        device.setUnitPrice(device.getUnitFx().toTry());
        device.setTotalPrice(device.getUnitPrice().multiply(BigDecimal.valueOf(2)));
        var labor = new com.pusula.backend.entity.ProposalItem();
        labor.setDescription("Montaj işçiliği"); labor.setQuantity(1);
        labor.setUnitPrice(new BigDecimal("2000")); labor.setTotalPrice(labor.getUnitPrice());
        p.setItems(List.of(device,labor));
        when(proposalRepository.findByIdAndCompanyId(88L,3L)).thenReturn(Optional.of(p));
        when(customerRepository.findById(4L)).thenReturn(Optional.of(Customer.builder().id(4L).companyId(3L).name("Örnek müşteri").build()));
        when(companyRepository.findById(3L)).thenReturn(Optional.of(com.pusula.backend.entity.Company.builder().id(3L).name("Örnek servis").build()));
        var pdf = service.generateProposalForm(88L,3L);
        if (Boolean.getBoolean("previewFx")) java.nio.file.Files.write(java.nio.file.Path.of("target/offer-fx.pdf"), pdf);
        var reader = new PdfReader(pdf);
        try {
            String text = new PdfTextExtractor(reader).getTextFromPage(1).replaceAll("\\s+"," ");
            assertTrue(text.contains("870,50 EUR") && text.contains("1.741,00 EUR") && text.contains("42,125 TL"), text);
            assertTrue(text.contains("2.000,00") && text.contains("90.407,54"), text);
            assertFalse(text.contains("USD") || text.contains("615,00"), text);
        } finally { reader.close(); }
    }

    @Test
    void regeneratedFormUsesSeparateRecordedTermsAndOnlyTheLinkedInstallationSale() throws Exception {
        var ticket = ServiceTicket.builder().id(90L).companyId(3L).customerId(4L)
                .createdAt(java.time.LocalDateTime.of(2026, 1, 31, 10, 0))
                .status(ServiceTicket.TicketStatus.COMPLETED).build();
        assertEquals(Boolean.TRUE, ticket.getItemizedWarrantyTerms());
        ticket.setCompletedAt(java.time.LocalDateTime.of(2026, 1, 31, 12, 0));
        var part = new ServiceUsedPart();
        part.setId(7L); part.setQuantityUsed(BigDecimal.ONE);
        var stock = new Inventory(); stock.setPartName("Pompa"); part.setInventory(stock);
        when(ticketRepository.findById(90L)).thenReturn(Optional.of(ticket));
        when(customerRepository.findById(4L)).thenReturn(Optional.of(Customer.builder().id(4L).companyId(3L).name("Örnek müşteri").build()));
        when(companyRepository.findById(3L)).thenReturn(Optional.of(com.pusula.backend.entity.Company.builder().id(3L).name("Örnek servis").build()));
        when(usedPartRepository.findByServiceTicketId(90L)).thenReturn(List.of(part));
        String plain = footer(service.generateServiceReport(90L));
        assertTrue(plain.contains("Parça · Pompa: 6 ay (varsayılan)") && plain.contains("1 (bir) yıl"),plain);

        var day = LocalDate.of(2026,1,31);
        ticket.setWarrantyRegister(new com.pusula.backend.entity.WarrantyRegister(List.of())
                .record(java.util.UUID.randomUUID(),"PART","Pompa","P-1","MANUFACTURER",24,day,7L)
                .record(java.util.UUID.randomUUID(),"LABOR","Montaj","","SERVICE",6,day));
        var sale = new com.pusula.backend.entity.RetailSale();
        sale.setSaleDate(day.minusDays(5));
        var item = new com.pusula.backend.entity.RetailSale.Item();
        item.setKind("DEVICE"); item.setLabel("Kombi"); item.setSerial("K-42"); item.setMonths(36);
        item.setProvider("MANUFACTURER"); item.setWarrantyEnd(sale.getSaleDate().plusMonths(36));
        sale.getLines().add(item);
        when(retailSaleRepository.findByCompanyIdAndCustomerIdAndInstallationTicketId(3L,4L,90L)).thenReturn(List.of(sale));
        byte[] bytes = service.generateServiceReport(90L);
        String covered = footer(bytes);
        assertTrue(covered.contains("Parça · Pompa: 24 ay") && covered.contains("İşçilik · Montaj: 6 ay"), covered);
        assertTrue(covered.contains("Cihaz · Kombi: 36 ay") && covered.contains("2026-01-26 / 2029-01-26"), covered);
        assertFalse(covered.contains("6 (altı)") || covered.contains("1 (bir) yıl"),covered);
        var extra = new ServiceUsedPart(); extra.setId(8L); extra.setQuantityUsed(BigDecimal.ONE);
        when(usedPartRepository.findByServiceTicketId(90L)).thenReturn(List.of(part,extra));
        bytes = service.generateServiceReport(90L);
        String mixed = footer(bytes);
        assertTrue(mixed.contains("Yedek Parça (satır #8): 6 ay (varsayılan)") && mixed.contains("Pompa: 24 ay"),mixed);
        assertFalse(mixed.contains("1 (bir) yıl") || mixed.contains("değişen yedek parçalar için") || mixed.contains("Pompa: 6 ay"));
        assertTrue(mixed.contains("45 gün") && mixed.contains("fatura"));
        var sample = System.getProperty("pusula.warranty.sample");
        if (sample != null) java.nio.file.Files.write(java.nio.file.Path.of(sample),bytes);
    }

    private static String footer(byte[] bytes) throws Exception {
        var r = new PdfReader(bytes);
        try {
            var all = new StringBuilder();
            var extractor = new PdfTextExtractor(r);
            for(int i=1;i<=r.getNumberOfPages();i++) all.append(extractor.getTextFromPage(i)).append(" ");
            String text = all.toString().replaceAll("\\s+"," ");
            assertTrue(text.contains("GARANTİ VE BİLGİLENDİRME"),text);
            return text.substring(text.indexOf("GARANTİ VE BİLGİLENDİRME"));
        } finally {r.close();}
    }

    @Test
    void quotedReceiptPrintsOnlyAppliedItemsAndTheDeliveredWarranty() throws Exception {
        var ticket =
                ServiceTicket.builder()
                        .id(321L)
                        .companyId(11L)
                        .customerId(222L)
                        .status(ServiceTicket.TicketStatus.COMPLETED)
                        .createdAt(java.time.LocalDateTime.now())
                        .build();
        var p =
                new com.pusula.backend.entity.TicketPlan(
                        List.of(
                                new com.pusula.backend.entity.TicketPlan.Line(
                                        1,
                                        "DEVICE",
                                        9L,
                                        "Arıtma pompası",
                                        2,
                                        new BigDecimal("100"),
                                        BigDecimal.TEN,
                                        12,
                                        "MANUFACTURER",
                                        1,
                                        "QA-001",
                                        false),
                                new com.pusula.backend.entity.TicketPlan.Line(
                                        2,
                                        "LABOR",
                                        null,
                                        "Montaj uygulaması",
                                        1,
                                        new BigDecimal("50"),
                                        BigDecimal.ZERO,
                                        0,
                                        null,
                                        1,
                                        "",
                                        false),
                                new com.pusula.backend.entity.TicketPlan.Line(
                                        3,
                                        "PART",
                                        8L,
                                        "Kullanılmayan test ürünü",
                                        1,
                                        BigDecimal.TEN,
                                        BigDecimal.ONE,
                                        3,
                                        "SERVICE",
                                        0,
                                        "",
                                        false)),
                        new BigDecimal("20"),
                        BigDecimal.TEN,
                        null);
        ticket.setQuotePlan(p.delivered(LocalDate.of(2026, 1, 2)));
        ticket.setPartsTotal(new BigDecimal("120"));
        ticket.setLaborFee(new BigDecimal("60"));
        ticket.setInvoiceTotal(new BigDecimal("170"));
        ticket.setCollectedAmount(new BigDecimal("170"));
        ticket.setDiscountAmount(BigDecimal.TEN);
        when(ticketRepository.findById(321L)).thenReturn(Optional.of(ticket));
        when(customerRepository.findById(222L))
                .thenReturn(
                        Optional.of(
                                Customer.builder().id(222L).companyId(11L).name("Test").build()));
        when(companyRepository.findById(11L))
                .thenReturn(
                        Optional.of(
                                com.pusula.backend.entity.Company.builder()
                                        .id(11L)
                                        .name("Test")
                                        .build()));
        byte[] receipt = service.generateServiceReport(321L);
        assertTrue(footer(receipt).contains("Cihaz · Arıtma pompası: 12 ay"));
        assertTrue(footer(receipt).contains("işçilik için 1 (bir) yıl"));
        var reader = new PdfReader(receipt);
        StringBuilder out = new StringBuilder();
        try {
            var extractor = new PdfTextExtractor(reader);
            for (int page = 1; page <= reader.getNumberOfPages(); page++)
                out.append(extractor.getTextFromPage(page));
        } finally {
            reader.close();
        }
        var pdf = out.toString();
        assertTrue(pdf.contains("QA-001"));
        assertTrue(pdf.contains("2027-01-02"));
        assertTrue(pdf.contains("Montaj uygulaması"));
        assertFalse(pdf.contains("Kullanılmayan test ürünü"));
        assertFalse(pdf.contains("6 (altı)"));
        assertTrue(
                pdf.replaceAll("\\s+", "")
                        .matches(
                                "(?s).*Montajuygulaması×160[.,]00.*ARATOPLAM:180[.,]00.*FİŞTOPLAMI:170[.,]00.*"),
                pdf);
        assertFalse(pdf.contains("İşçilik / Servis Hizmet Bedeli"));
    }

    @Test
    void monthlyProfitUsesInvoiceRevenueAndSnapshotPartCost() {
        LocalDate completionDate = LocalDate.now().withDayOfMonth(2);
        ServiceTicket ticket = new ServiceTicket();
        ticket.setId(100L);
        ticket.setCompanyId(10L);
        ticket.setStatus(ServiceTicket.TicketStatus.COMPLETED);
        ticket.setCompletedAt(completionDate.atTime(12, 0));
        ticket.setPartsTotal(new BigDecimal("500.00"));
        ticket.setLaborFee(BigDecimal.ZERO);
        ticket.setInvoiceTotal(new BigDecimal("500.00"));
        ticket.setCollectedAmount(new BigDecimal("500.00"));

        Inventory inventory = Inventory.builder()
                .id(20L)
                .companyId(10L)
                .partName("Parça")
                .quantity(1)
                .buyPrice(new BigDecimal("999.00"))
                .sellPrice(new BigDecimal("500.00"))
                .build();
        ServiceUsedPart usedPart = ServiceUsedPart.builder()
                .companyId(10L)
                .inventory(inventory)
                .quantityUsed(1)
                .buyingPriceSnapshot(new BigDecimal("400.00"))
                .sellingPriceSnapshot(new BigDecimal("500.00"))
                .build();

        when(ticketRepository.findAll()).thenReturn(List.of(ticket));
        when(expenseRepository.findByCompanyId(10L)).thenReturn(List.of());
        when(usedPartRepository.findByServiceTicketId(100L)).thenReturn(List.of(usedPart));

        List<MonthlySummaryDTO> summaries = service.getMonthlyArchives(10L);

        assertEquals(1, summaries.size());
        assertEquals(new BigDecimal("500.00"), summaries.get(0).getTotalIncome());
        assertEquals(new BigDecimal("500.00"), summaries.get(0).getTotalCollected());
        assertEquals(BigDecimal.ZERO, summaries.get(0).getCurrentAccountTransferred());
        assertEquals(new BigDecimal("400.00"), summaries.get(0).getTotalExpense());
        assertEquals(new BigDecimal("100.00"), summaries.get(0).getNetProfit());
    }

    @Test
    void monthlyProfitDoesNotRecognizeCurrentAccountCollectionAsSecondSale() {
        LocalDate completionDate = LocalDate.of(2025, 8, 5);
        LocalDate collectionDate = LocalDate.of(2025, 9, 3);

        ServiceTicket originalSale = new ServiceTicket();
        originalSale.setId(100L);
        originalSale.setCompanyId(10L);
        originalSale.setStatus(ServiceTicket.TicketStatus.COMPLETED);
        originalSale.setCompletedAt(completionDate.atTime(12, 0));
        originalSale.setInvoiceTotal(new BigDecimal("135000.00"));
        originalSale.setCollectedAmount(BigDecimal.ZERO);
        originalSale.setPaymentMethod(PaymentMethod.CURRENT_ACCOUNT);

        ServiceTicket laterCollection = new ServiceTicket();
        laterCollection.setId(101L);
        laterCollection.setCompanyId(10L);
        laterCollection.setStatus(ServiceTicket.TicketStatus.COMPLETED);
        laterCollection.setCompletedAt(collectionDate.atTime(13, 0));
        laterCollection.setCollectionDate(collectionDate);
        laterCollection.setCollectedAmount(new BigDecimal("135000.00"));
        laterCollection.setCurrentAccountPayment(true);

        FinancialTransaction collectionMovement = new FinancialTransaction();
        collectionMovement.setCompanyId(10L);
        collectionMovement.setDirection(FinancialTransaction.Direction.INCOME);
        collectionMovement.setCategory(FinancialTransaction.Category.CURRENT_ACCOUNT_COLLECTION);
        collectionMovement.setStatus(FinancialTransaction.Status.POSTED);
        collectionMovement.setEffectiveDate(collectionDate);
        collectionMovement.setAmount(new BigDecimal("135000.00"));
        collectionMovement.setCounterpartyName("Kurum carisi");

        when(ticketRepository.findAll()).thenReturn(List.of(originalSale, laterCollection));
        when(expenseRepository.findByCompanyId(10L)).thenReturn(List.of());
        when(usedPartRepository.findByServiceTicketId(100L)).thenReturn(List.of());
        when(financialTransactionRepository.findByCompanyIdAndStatusAndCategory(
                10L, FinancialTransaction.Status.POSTED,
                FinancialTransaction.Category.CURRENT_ACCOUNT_COLLECTION))
                .thenReturn(List.of(collectionMovement));

        List<MonthlySummaryDTO> summaries = service.getMonthlyArchives(10L);

        assertEquals(2, summaries.size());

        MonthlySummaryDTO collectionMonth = summaries.get(0);
        assertEquals("2025-09", collectionMonth.getPeriod());
        assertEquals(BigDecimal.ZERO, collectionMonth.getTotalIncome());
        assertEquals(BigDecimal.ZERO, collectionMonth.getCurrentAccountTransferred());
        assertEquals(new BigDecimal("135000.00"), collectionMonth.getTotalCollected());
        assertEquals(BigDecimal.ZERO, collectionMonth.getNetProfit());
        assertEquals(new BigDecimal("135000.00"), collectionMonth.getNetCash());

        MonthlySummaryDTO saleMonth = summaries.get(1);
        assertEquals("2025-08", saleMonth.getPeriod());
        assertEquals(new BigDecimal("135000.00"), saleMonth.getTotalIncome());
        assertEquals(new BigDecimal("135000.00"), saleMonth.getCurrentAccountTransferred());
        assertEquals(BigDecimal.ZERO, saleMonth.getTotalCollected());
        assertEquals(new BigDecimal("135000.00"), saleMonth.getNetProfit());
        assertEquals(BigDecimal.ZERO, saleMonth.getNetCash());
    }

    @Test
    void discountReducesSalesAndProfitButNotCashTwiceAndIsListedInMonthlyPdf() throws Exception {
        LocalDate date = LocalDate.of(2026, 8, 5);
        ServiceTicket ticket = new ServiceTicket(); ticket.setId(100L); ticket.setCompanyId(10L);
        ticket.setCustomerId(50L); ticket.setStatus(ServiceTicket.TicketStatus.COMPLETED);
        ticket.setCompletedAt(date.atTime(12, 0)); ticket.setCollectionDate(date);
        ticket.setPartsTotal(new BigDecimal("500.00")); ticket.setLaborFee(BigDecimal.ZERO);
        ticket.setDiscountType("AMOUNT"); ticket.setDiscountValue(new BigDecimal("100.00"));
        ticket.setDiscountAmount(new BigDecimal("100.00"));
        ticket.setInvoiceTotal(new BigDecimal("400.00"));
        ticket.setCollectedAmount(new BigDecimal("250.00"));
        ticket.setOutstandingAmount(new BigDecimal("150.00"));
        ticket.setPaymentMethod(PaymentMethod.CASH);
        ServiceUsedPart part =
                ServiceUsedPart.builder()
                        .companyId(10L)
                        .quantityUsed(1)
                        .buyingPriceSnapshot(new BigDecimal("200.00"))
                        .sellingPriceSnapshot(new BigDecimal("500.00"))
                        .build();
        when(ticketRepository.findAll()).thenReturn(List.of(ticket));
        when(expenseRepository.findByCompanyId(10L)).thenReturn(List.of());
        when(usedPartRepository.findByServiceTicketId(100L)).thenReturn(List.of(part));
        var summary = service.getMonthlyArchives(10L).get(0);
        assertEquals(new BigDecimal("400.00"), summary.getTotalIncome());
        assertEquals(new BigDecimal("100.00"), summary.getTotalDiscounts());
        assertEquals(new BigDecimal("200.00"), summary.getNetProfit());
        assertEquals(new BigDecimal("250.00"), summary.getTotalCollected());
        assertEquals(new BigDecimal("150.00"), summary.getCurrentAccountTransferred());
        when(customerRepository.findById(50L))
                .thenReturn(Optional.of(Customer.builder().id(50L).name("Test Müşteri").build()));
        byte[] monthlyPdf = service.generateMonthlyPDF(YearMonth.of(2026, 8), 10L);
        savePreview("monthly-discount.pdf", monthlyPdf);
        PdfReader reader = new PdfReader(monthlyPdf);
        StringBuilder text = new StringBuilder();
        try { for (int page = 1; page <= reader.getNumberOfPages(); page++) text.append(new PdfTextExtractor(reader).getTextFromPage(page)); }
        finally { reader.close(); }
        assertTrue(text.toString().contains("İskonto"));
        assertTrue(text.toString().contains("net satıştan düşülmüştür"));
    }

    @Test
    void servicePdfSeparatesDiscountInstitutionAndCustomerDebt() throws Exception {
        ServiceTicket ticket = new ServiceTicket(); ticket.setId(100L); ticket.setCompanyId(10L); ticket.setCustomerId(50L);
        ticket.setStatus(ServiceTicket.TicketStatus.COMPLETED); ticket.setCompletedAt(java.time.LocalDateTime.of(2026, 8, 5, 12, 0));
        ticket.setPartsTotal(new BigDecimal("3000.00"));
        ticket.setLaborFee(new BigDecimal("2000.00"));
        ticket.setDiscountType("PERCENT");
        ticket.setDiscountValue(new BigDecimal("10.00"));
        ticket.setDiscountAmount(new BigDecimal("500.00"));
        ticket.setInvoiceTotal(new BigDecimal("4500.00"));
        ticket.setCollectedAmount(new BigDecimal("1500.00"));
        ticket.setOutstandingAmount(new BigDecimal("3000.00"));
        ticket.setBillingPartyAmount(new BigDecimal("2000.00"));
        ticket.setBillingParty(
                com.pusula.backend.entity.AccountParty.builder()
                        .id(90L)
                        .displayName("Test Kurum")
                        .build());
        when(ticketRepository.findById(100L)).thenReturn(Optional.of(ticket));
        when(customerRepository.findById(50L))
                .thenReturn(Optional.of(Customer.builder().id(50L).name("Test Müşteri").build()));
        when(companyRepository.findById(10L))
                .thenReturn(
                        Optional.of(
                                com.pusula.backend.entity.Company.builder()
                                        .id(10L)
                                        .name("Test")
                                        .build()));
        ServiceUsedPart usedPart =
                ServiceUsedPart.builder()
                        .companyId(10L)
                        .quantityUsed(1)
                        .sellingPriceSnapshot(new BigDecimal("3000.00"))
                        .buyingPriceSnapshot(new BigDecimal("1000.00"))
                        .build();
        when(usedPartRepository.findByServiceTicketId(100L)).thenReturn(List.of(usedPart));
        byte[] servicePdf = service.generateServiceReport(100L);
        savePreview("service-discount.pdf", servicePdf);
        PdfReader reader = new PdfReader(servicePdf);
        StringBuilder text = new StringBuilder();
        try { for (int page = 1; page <= reader.getNumberOfPages(); page++) text.append(new PdfTextExtractor(reader).getTextFromPage(page)); }
        finally { reader.close(); }
        assertTrue(text.toString().contains("ARA TOPLAM"));
        assertTrue(text.toString().contains("İSKONTO (%10)"));
        assertTrue(text.toString().contains("KURUM CARİSİ"));
        assertTrue(text.toString().contains("MÜŞTERİ CARİSİ"));
    }

    private static void savePreview(String name, byte[] pdf) throws java.io.IOException {
        String output = System.getProperty("collection.pdf.output");
        if (output == null) return;
        java.nio.file.Path directory = java.nio.file.Path.of(output);
        java.nio.file.Files.createDirectories(directory);
        java.nio.file.Files.write(directory.resolve(name), pdf);
    }


    @Test
    void monthlyReportShowsPartialCashRemainderAsCurrentAccountTransfer() {
        LocalDate completionDate = LocalDate.of(2026, 7, 23);

        ServiceTicket ticket = new ServiceTicket();
        ticket.setId(801L);
        ticket.setCompanyId(10L);
        ticket.setStatus(ServiceTicket.TicketStatus.COMPLETED);
        ticket.setCompletedAt(completionDate.atTime(12, 0));
        ticket.setCollectionDate(completionDate);
        ticket.setPaymentMethod(PaymentMethod.CASH);
        ticket.setPartsTotal(BigDecimal.ZERO);
        ticket.setLaborFee(new BigDecimal("185304.00"));
        ticket.setInvoiceTotal(new BigDecimal("185304.00"));
        ticket.setCollectedAmount(new BigDecimal("100000.00"));
        ticket.setOutstandingAmount(new BigDecimal("85304.00"));

        when(ticketRepository.findAll()).thenReturn(List.of(ticket));
        when(expenseRepository.findByCompanyId(10L)).thenReturn(List.of());
        when(usedPartRepository.findByServiceTicketId(801L)).thenReturn(List.of());

        List<MonthlySummaryDTO> summaries = service.getMonthlyArchives(10L);

        assertEquals(1, summaries.size());
        MonthlySummaryDTO summary = summaries.get(0);
        assertEquals(new BigDecimal("185304.00"), summary.getTotalIncome());
        assertEquals(new BigDecimal("100000.00"), summary.getTotalCollected());
        assertEquals(new BigDecimal("85304.00"), summary.getCurrentAccountTransferred());
        assertEquals(new BigDecimal("185304.00"), summary.getNetProfit());
        assertEquals(new BigDecimal("100000.00"), summary.getNetCash());
    }

    @Test
    void monthlyReportSeparatesProfitabilityFromCashMovements() {
        LocalDate date = LocalDate.of(2026, 3, 9);
        ServiceTicket sale = new ServiceTicket();
        sale.setId(900L);
        sale.setCompanyId(10L);
        sale.setStatus(ServiceTicket.TicketStatus.COMPLETED);
        sale.setCompletedAt(date.atTime(12, 0));
        sale.setCollectionDate(date);
        sale.setInvoiceTotal(new BigDecimal("10000.00"));
        sale.setCollectedAmount(new BigDecimal("7000.00"));
        sale.setOutstandingAmount(new BigDecimal("3000.00"));
        sale.setPaymentMethod(PaymentMethod.CASH);

        Expense serviceExpense = Expense.builder()
                .companyId(10L)
                .category(ExpenseCategory.MATERIAL)
                .amount(new BigDecimal("1000.00"))
                .date(date)
                .financialTreatment(ExpenseTreatment.SERVICE_DIRECT_EXPENSE)
                .build();
        Expense operatingExpense = Expense.builder()
                .companyId(10L)
                .category(ExpenseCategory.RENT)
                .amount(new BigDecimal("2000.00"))
                .date(date)
                .financialTreatment(ExpenseTreatment.OPERATING_EXPENSE)
                .build();
        Expense debtPrincipalPayment = Expense.builder()
                .companyId(10L)
                .category(ExpenseCategory.MATERIAL)
                .amount(new BigDecimal("4000.00"))
                .date(date)
                .financialTreatment(ExpenseTreatment.CASH_ONLY)
                .build();

        when(ticketRepository.findAll()).thenReturn(List.of(sale));
        when(expenseRepository.findByCompanyId(10L))
                .thenReturn(List.of(serviceExpense, operatingExpense, debtPrincipalPayment));
        when(usedPartRepository.findByServiceTicketId(900L)).thenReturn(List.of());

        MonthlySummaryDTO summary = service.getMonthlyArchives(10L).get(0);

        assertEquals(new BigDecimal("3000.00"), summary.getCurrentAccountTransferred());
        assertEquals(new BigDecimal("7000.00"), summary.getCashCardCollections());
        assertEquals(BigDecimal.ZERO, summary.getCurrentAccountCollections());
        assertEquals(new BigDecimal("1000.00"), summary.getServiceDirectCost());
        assertEquals(new BigDecimal("2000.00"), summary.getOtherOperatingExpenses());
        assertEquals(new BigDecimal("3000.00"), summary.getTotalProfitExpenses());
        assertEquals(new BigDecimal("7000.00"), summary.getNetProfit());
        assertEquals(new BigDecimal("1000.00"), summary.getServiceCashExpenses());
        assertEquals(new BigDecimal("6000.00"), summary.getOtherCashExpenses());
        assertEquals(new BigDecimal("7000.00"), summary.getTotalCashExpenses());
        assertEquals(BigDecimal.ZERO.setScale(2), summary.getNetCash());
    }

    @Test
    void monthlyPdfListsSalesAndProfitExpensesWithoutCashOnlyMovements() throws Exception {
        LocalDate date = LocalDate.of(2026, 8, 1);
        ServiceTicket sale = new ServiceTicket();
        sale.setId(787L);
        sale.setCompanyId(10L);
        sale.setCustomerId(50L);
        sale.setStatus(ServiceTicket.TicketStatus.COMPLETED);
        sale.setCompletedAt(date.atTime(12, 0));
        sale.setCollectionDate(date);
        sale.setDescription("2 Klima Bakım");
        sale.setInvoiceTotal(new BigDecimal("1800.00"));
        sale.setCollectedAmount(new BigDecimal("1800.00"));
        sale.setPaymentMethod(PaymentMethod.CASH);

        Expense rent = Expense.builder()
                .companyId(10L)
                .category(ExpenseCategory.RENT)
                .description("Ağustos Kirası")
                .amount(new BigDecimal("28000.00"))
                .date(date)
                .financialTreatment(ExpenseTreatment.OPERATING_EXPENSE)
                .build();
        Expense debtPayment = Expense.builder()
                .companyId(10L)
                .category(ExpenseCategory.MATERIAL)
                .description("Borç Ödemesi: Tedarikçi")
                .amount(new BigDecimal("36000.00"))
                .date(date)
                .financialTreatment(ExpenseTreatment.CASH_ONLY)
                .build();

        when(ticketRepository.findAll()).thenReturn(List.of(sale));
        when(expenseRepository.findByCompanyId(10L)).thenReturn(List.of(rent, debtPayment));
        when(expenseRepository.findByCompanyIdAndDateBetween(10L, date, date.withDayOfMonth(31)))
                .thenReturn(List.of(rent, debtPayment));
        when(customerRepository.findById(50L)).thenReturn(Optional.of(Customer.builder()
                .id(50L)
                .companyId(10L)
                .name("Eren Taştan")
                .build()));
        when(usedPartRepository.findByServiceTicketId(787L)).thenReturn(List.of());

        byte[] pdf = service.generateMonthlyPDF(YearMonth.of(2026, 8), 10L);
        PdfReader reader = new PdfReader(pdf);
        StringBuilder text = new StringBuilder();
        PdfTextExtractor extractor = new PdfTextExtractor(reader);
        for (int page = 1; page <= reader.getNumberOfPages(); page++) {
            text.append(extractor.getTextFromPage(page));
        }
        reader.close();

        String reportText = text.toString();
        assertTrue(reportText.contains("Eren Taştan"));
        assertTrue(reportText.contains("2 Klima Bakım"));
        assertTrue(reportText.contains("Ağustos Kirası"));
        assertFalse(reportText.contains("Borç Ödemesi"));
        assertFalse(reportText.contains("Net Nakit"));
    }
}
