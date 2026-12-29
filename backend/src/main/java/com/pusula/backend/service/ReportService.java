package com.pusula.backend.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class ReportService {

        private final ServiceTicketRepository ticketRepository;
        private final CustomerRepository customerRepository;
        private final CompanyRepository companyRepository;
        private final DailyClosingRepository dailyClosingRepository;
        private final ExpenseRepository expenseRepository;
        private final UserRepository userRepository;
        private final ServiceTicketNoteRepository serviceTicketNoteRepository;
        private final FinancialTransactionRepository financialTransactionRepository;

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

        // Modern color palette (matches frontend app design)
        private static final Color BRAND_COLOR = new Color(2, 10, 85); // Dark blue
        private static final Color TABLE_HEADER_BG = new Color(51, 65, 85); // Slate-700
        private static final Color TABLE_HEADER_TEXT = Color.WHITE;
        private static final Color BORDER_COLOR = new Color(203, 213, 225); // Slate-300
        private static final Color TEXT_MUTED = new Color(100, 116, 139); // Slate-500
        private static final Color ACCENT_GREEN = new Color(22, 163, 74); // Green-600
        private static final Color ACCENT_ORANGE = new Color(234, 88, 12); // Orange-600
        private static final Color ACCENT_RED = new Color(185, 28, 28); // Red-700

        private static BaseFont interBaseFont;
        private static Font HEADER_FONT;
        private static Font SECTION_FONT;
        private static Font NORMAL_FONT;
        private static Font SMALL_FONT;
        private static Font SMALL_BOLD_FONT;
        private static Font TABLE_HEADER_FONT;
        private static Font TOTAL_FONT;

        /**
         * Prefer classpath {@code /fonts/Inter.ttf}; VPS JAR'larında dosya yoksa veya
         * {@code BaseFont.createFont("/fonts/...")} yerel dosya yoluna çözülürse üretimde kırılıyordu.
         */
        private static BaseFont loadEmbeddedOrSystemFont() throws Exception {
                try (InputStream in = ReportService.class.getResourceAsStream("/fonts/Inter.ttf")) {
                        if (in != null) {
                                byte[] fontBytes = in.readAllBytes();
                return BaseFont.createFont(
                        "Inter.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, fontBytes, null);
                        }
                }
                return BaseFont.createFont(BaseFont.HELVETICA, "Cp1254", BaseFont.NOT_EMBEDDED);
        }

        static {
                try {
                        interBaseFont = loadEmbeddedOrSystemFont();
                        HEADER_FONT = new Font(interBaseFont, 18, Font.BOLD, BRAND_COLOR);
                        SECTION_FONT = new Font(interBaseFont, 12, Font.BOLD, BRAND_COLOR);
                        NORMAL_FONT = new Font(interBaseFont, 10, Font.NORMAL, Color.BLACK);
                        SMALL_FONT = new Font(interBaseFont, 8, Font.NORMAL, TEXT_MUTED);
                        SMALL_BOLD_FONT = new Font(interBaseFont, 8, Font.BOLD, Color.BLACK);
                        TABLE_HEADER_FONT = new Font(interBaseFont, 10, Font.BOLD, TABLE_HEADER_TEXT);
                        TOTAL_FONT = new Font(interBaseFont, 11, Font.BOLD, ACCENT_GREEN);
                } catch (Exception e) {
                        throw new ExceptionInInitializerError(e);
                }
        }

        /** OpenPDF Paragraph/Phrase does not accept null text; DB outliers still slip through. */
        private static String safePdfText(String s) {
                return s != null ? s : "";
        }

        private final ServiceUsedPartRepository serviceUsedPartRepository;
        private final ProposalRepository proposalRepository;
        private final RetailSaleRepository retailSaleRepository;

        public ReportService(ServiceTicketRepository ticketRepository,
                        CustomerRepository customerRepository,
                        CompanyRepository companyRepository,
                        DailyClosingRepository dailyClosingRepository,
                        ExpenseRepository expenseRepository,
                        UserRepository userRepository,
                        ServiceUsedPartRepository serviceUsedPartRepository,
                        ProposalRepository proposalRepository,
                        ServiceTicketNoteRepository serviceTicketNoteRepository,
                        FinancialTransactionRepository financialTransactionRepository,
                        RetailSaleRepository retailSaleRepository) {
                this.retailSaleRepository = retailSaleRepository;
                this.ticketRepository = ticketRepository;
                this.customerRepository = customerRepository;
                this.companyRepository = companyRepository;
                this.dailyClosingRepository = dailyClosingRepository;
                this.expenseRepository = expenseRepository;
                this.userRepository = userRepository;
                this.serviceUsedPartRepository = serviceUsedPartRepository;
                this.proposalRepository = proposalRepository;
                this.serviceTicketNoteRepository = serviceTicketNoteRepository;
                this.financialTransactionRepository = financialTransactionRepository;
        }

        /**
         * Generate Service Report PDF for a completed ticket (Professional Layout)
         */
        @Transactional(readOnly = true)
        public byte[] generateServiceReport(Long ticketId) {
        ServiceTicket ticket =
                ticketRepository
                        .findById(ticketId)
                        .orElseThrow(() -> new RuntimeException("Ticket not found: " + ticketId));

                Customer customer = customerRepository.findById(ticket.getCustomerId())
                                .orElseThrow(() -> new RuntimeException("Customer not found"));

                Company company = companyRepository.findById(ticket.getCompanyId())
                                .orElseThrow(() -> new RuntimeException("Company not found"));

                User technician = null;
                if (ticket.getAssignedTechnicianId() != null) {
                        technician = userRepository.findById(ticket.getAssignedTechnicianId()).orElse(null);
                }

                try {
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        Document document = new Document(PageSize.A4, 30, 30, 30, 30); // Reduced margins
                        PdfWriter.getInstance(document, baos);
                        document.open();

                        // 1. HEADER SECTION (Logo Left, Info Right)
                        addHeaderSection(document, company);

                        // 2. TITLE
                        Paragraph title = new Paragraph("SERVİS FORMU", HEADER_FONT);
                        title.setAlignment(Element.ALIGN_CENTER);
                        title.setSpacingBefore(10);
                        title.setSpacingAfter(10);
                        document.add(title);

                        // 3. CUSTOMER & DATES (Left: Customer, Right: Dates)
                        addCustomerAndDates(document, customer, ticket);

                        // 4. TECHNICIAN NOTE (Full Width)
                        addTechnicianNote(document, ticket);

                        // 5. FINANCIALS (Parts & Service Fee Table + Totals)
                        var usedParts = serviceUsedPartRepository.findByServiceTicketId(ticket.getId());
                        addFinancialSection(document, ticket, usedParts);

                        // 6. SIGNATURES (Left: Tech, Right: Customer)
                        addSignatureSection(document, technician, customer, ticket);

            // 7. FOOTER (Warranty Info)
                        var sales = retailSaleRepository.findByCompanyIdAndCustomerIdAndInstallationTicketId(
                                ticket.getCompanyId(), ticket.getCustomerId(), ticket.getId());
                        addFooterSection(document, ticket, ServiceFormWarrantyText.from(ticket, usedParts, sales));

                        document.close();
                        return baos.toByteArray();

                } catch (Exception e) {
                        throw new RuntimeException("Failed to generate service PDF", e);
                }
        }

        // ========== LAYOUT HELPERS ==========

        private void addHeaderSection(Document document, Company company) throws DocumentException {
                PdfPTable headerTable = new PdfPTable(2);
                headerTable.setWidthPercentage(100);
                headerTable.setWidths(new float[] { 1f, 1f }); // Equal width, but content aligned

                // Left: Logo
                PdfPCell logoCell = new PdfPCell();
                logoCell.setBorder(Rectangle.NO_BORDER);
                logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
                logoCell.setHorizontalAlignment(Element.ALIGN_LEFT);

                boolean placedLogo = false;
                if (company.getLogoPath() != null && !company.getLogoPath().isEmpty()) {
                        try {
                java.nio.file.Path path = java.nio.file.Paths.get("uploads", company.getLogoPath());
                                if (java.nio.file.Files.exists(path)) {
                                        Image logo = Image.getInstance(path.toAbsolutePath().toString());
                                        logo.scaleToFit(120, 60);
                                        logoCell.addElement(logo);
                                        placedLogo = true;
                                }
                        } catch (Exception e) {
                                // Ignore if logo fails
                        }
                }
                if (!placedLogo) {
                        Paragraph p = new Paragraph(safePdfText(company.getName()), SECTION_FONT);
                        logoCell.addElement(p);
                }
                headerTable.addCell(logoCell);

                // Right: Company Info
                PdfPCell infoCell = new PdfPCell();
                infoCell.setBorder(Rectangle.NO_BORDER);
                infoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
                infoCell.setHorizontalAlignment(Element.ALIGN_RIGHT);

                Paragraph nameP = new Paragraph(safePdfText(company.getName()), SECTION_FONT);
                nameP.setAlignment(Element.ALIGN_RIGHT);
                infoCell.addElement(nameP);

        Paragraph addressP =
                new Paragraph(company.getAddress() != null ? company.getAddress() : "", SMALL_FONT);
                addressP.setAlignment(Element.ALIGN_RIGHT);
                infoCell.addElement(addressP);

        Paragraph phoneP =
                new Paragraph(company.getPhone() != null ? company.getPhone() : "", SMALL_FONT);
                phoneP.setAlignment(Element.ALIGN_RIGHT);
                infoCell.addElement(phoneP);

        Paragraph emailP =
                new Paragraph(company.getEmail() != null ? company.getEmail() : "", SMALL_FONT);
                emailP.setAlignment(Element.ALIGN_RIGHT);
                infoCell.addElement(emailP);

                headerTable.addCell(infoCell);
                document.add(headerTable);
        }

        private void addCustomerAndDates(Document document, Customer customer, ServiceTicket ticket)
                        throws DocumentException {
                PdfPTable table = new PdfPTable(2);
                table.setWidthPercentage(100);
                table.setSpacingBefore(15);
                table.setWidths(new float[] { 1f, 1f });

                // Left: Customer Info
                PdfPCell customerCell = new PdfPCell();
                customerCell.setBorder(Rectangle.NO_BORDER);
                customerCell.setVerticalAlignment(Element.ALIGN_TOP);

                Paragraph custTitle = new Paragraph("MÜŞTERİ BİLGİLERİ", SECTION_FONT);
                custTitle.setSpacingAfter(5);
                customerCell.addElement(custTitle);

        customerCell.addElement(
                new Paragraph("Ad Soyad: " + safePdfText(customer.getName()), NORMAL_FONT));
                if (customer.getAddress() != null && !customer.getAddress().isEmpty()) {
            customerCell.addElement(new Paragraph("Adres: " + customer.getAddress(), SMALL_FONT));
                }
                String phone = customer.getPhone() != null ? customer.getPhone() : "-";
                customerCell.addElement(new Paragraph("Telefon: " + phone, SMALL_FONT));
                table.addCell(customerCell);

                // Right: Dates
                PdfPCell dateCell = new PdfPCell();
                dateCell.setBorder(Rectangle.NO_BORDER);
                dateCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                dateCell.setVerticalAlignment(Element.ALIGN_TOP);

                DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        // The application date is the business date selected when the service
        // ticket is opened. createdAt only describes when the row was persisted,
        // which can be today for a historical ticket entered later.
        String startDate =
                ticket.getScheduledDate() != null
                        ? ticket.getScheduledDate().format(fmt)
                        : ticket.getCreatedAt() != null ? ticket.getCreatedAt().format(fmt) : "-";
                String endDate = "-";
                if (ticket.getStatus() == ServiceTicket.TicketStatus.COMPLETED
                                && ticket.getEffectiveCompletedAt() != null) {
                        endDate = ticket.getEffectiveCompletedAt().format(fmt);
                }

                Paragraph pStart = new Paragraph("Müracaat Tarihi: " + startDate, NORMAL_FONT);
                pStart.setAlignment(Element.ALIGN_RIGHT);
                dateCell.addElement(pStart);

                Paragraph pEnd = new Paragraph("Bitiş Tarihi: " + endDate, NORMAL_FONT);
                pEnd.setAlignment(Element.ALIGN_RIGHT);
                pEnd.setSpacingBefore(3);
                dateCell.addElement(pEnd);

                table.addCell(dateCell);
                document.add(table);
        }

        private void addTechnicianNote(Document document, ServiceTicket ticket) throws DocumentException {
                Paragraph title = new Paragraph("TEKNİSYEN NOTU", SECTION_FONT);
                title.setSpacingBefore(15);
                title.setSpacingAfter(5);
                document.add(title);

                PdfPTable table = new PdfPTable(1);
                table.setWidthPercentage(100);
                List<String> noteLines = new ArrayList<>();
                if (ticket.getNotes() != null && !ticket.getNotes().isBlank()) {
                        noteLines.add(ticket.getNotes());
                }
        serviceTicketNoteRepository
                .findByServiceTicketIdAndCompanyIdOrderByCreatedAtAsc(
                        ticket.getId(), ticket.getCompanyId())
                .forEach(
                        note ->
                                noteLines.add(
                                        String.format(
                                                "%s - %s: %s",
                                                note.getCreatedAt()
                                                        .format(
                                                                DateTimeFormatter.ofPattern(
                                                                        "dd/MM/yyyy HH:mm")),
                                                note.getAuthorName(),
                                                note.getContent())));
        PdfPCell cell =
                new PdfPCell(
                        new Paragraph(
                                noteLines.isEmpty() ? "-" : String.join("\n\n", noteLines),
                                NORMAL_FONT));
                cell.setPadding(8);
                cell.setBorderColor(Color.LIGHT_GRAY);
                cell.setMinimumHeight(50f);
                cell.setBackgroundColor(new Color(250, 250, 250));
                table.addCell(cell);
                document.add(table);
        }

        private void addFinancialSection(Document document, ServiceTicket ticket, List<ServiceUsedPart> usedParts) throws DocumentException {
                PdfPTable table = new PdfPTable(2);
                table.setWidthPercentage(100);
                table.setSpacingBefore(10);
                table.setWidths(new float[] { 4f, 1f }); // Description, Amount

                // Header
                addCellToTable(table, "YAPILAN İŞLEM / KULLANILAN PARÇA", true, Element.ALIGN_LEFT);
                addCellToTable(table, "TUTAR", true, Element.ALIGN_RIGHT);

                boolean warranty = ticket.getPaymentMethod() == PaymentMethod.WARRANTY
                                && ticket.getBillingParty() == null;
                BigDecimal subTotal = BigDecimal.ZERO;

                // 1. List Used Parts
                for (ServiceUsedPart part : usedParts) {
                        String partName = WarrantyTerms.partName(part);
                        BigDecimal unitPrice = part.getSellingPriceSnapshot() != null ? part.getSellingPriceSnapshot()
                                        : BigDecimal.ZERO;
                        BigDecimal qty = part.getQuantityUsed() != null ? part.getQuantityUsed() : BigDecimal.ZERO;
                        BigDecimal price = warranty ? BigDecimal.ZERO : unitPrice.multiply(qty);
                        subTotal = subTotal.add(price);

                        String desc = String.format("%s (%s %s)", partName, formatQuantity(qty),
                                        unitLabel(part.getUnitOfMeasure()));
                        addCellToTable(table, desc, false, Element.ALIGN_LEFT);
            addCellToTable(table, String.format("%.2f ₺", price), false, Element.ALIGN_RIGHT);
                }

        var plan = ticket.getQuotePlan();
        if (plan != null)
            for (var line : plan.view()) {
                if (line.used() == null || line.used() == 0) continue;
                var amount = warranty ? BigDecimal.ZERO : line.amount();
                String info =
                        ("DEVICE".equals(line.kind()) ? "Cihaz" : "PART".equals(line.kind()) ? "Parça" : "İşçilik") + " · " + line.description()
                                + " × "
                                + line.used()
                                + (line.covered() ? " (garanti kapsamında)" : "")
                                + (line.serials() == null || line.serials().isBlank()
                                        ? ""
                                        : " · Seri: " + line.serials());
                if (line.endDate() != null)
                    info +=
                            " · "
                                    + ("MANUFACTURER".equals(line.provider())
                                            ? "Üretici"
                                            : "Servis")
                                    + " garantisi: "
                                    + line.startDate()
                                    + " / "
                                    + line.endDate();
                addCellToTable(table, info, false, Element.ALIGN_LEFT);
                addCellToTable(table, String.format("%.2f ₺", amount), false, Element.ALIGN_RIGHT);
                subTotal = subTotal.add(amount);
            }
                // 2. Service Fee (Labor)
                BigDecimal serviceFee = warranty
                                ? BigDecimal.ZERO
                                : ticket.getLaborFee() != null
                                                ? ticket.getLaborFee()
                                                // Legacy mobile clients sent one invoice amount. Subtract the
                                                // already listed parts so the PDF does not count them twice.
                                                : ticket.getEffectiveInvoiceTotal().subtract(subTotal)
                                                                .max(BigDecimal.ZERO);
        if (plan != null && ticket.getLaborFee() != null && !warranty)
            serviceFee = serviceFee.subtract(plan.total(true)).max(BigDecimal.ZERO);
                subTotal = subTotal.add(serviceFee);

        if (plan == null || serviceFee.signum() != 0) {
            addCellToTable(
                    table,
                    plan == null ? "İşçilik / Servis Hizmet Bedeli" : "Ek işçilik / servis",
                    false,
                    Element.ALIGN_LEFT);
            addCellToTable(table, String.format("%.2f ₺", serviceFee), false, Element.ALIGN_RIGHT);
        }

                // Fill empty rows if list is short
                int rowsFilled = usedParts.size() + 1;
                for (int i = rowsFilled; i < 5; i++) {
                        addCellToTable(table, " ", false, Element.ALIGN_LEFT);
                        addCellToTable(table, " ", false, Element.ALIGN_RIGHT);
                }

                document.add(table);

                // Totals
                PdfPTable totalsTable = new PdfPTable(2);
                totalsTable.setWidthPercentage(100);
                totalsTable.setWidths(new float[] { 4f, 1f });

                BigDecimal invoiceTotal = ticket.usesStructuredPricing()
                                ? ticket.getEffectiveInvoiceTotal()
                                : subTotal;
                BigDecimal collected = !ticket.usesStructuredPricing()
                                && ticket.getPaymentMethod() == com.pusula.backend.entity.PaymentMethod.CURRENT_ACCOUNT
                                                ? BigDecimal.ZERO
                                                : (ticket.getCollectedAmount() != null
                                                                ? ticket.getCollectedAmount()
                                                                : BigDecimal.ZERO);
                BigDecimal outstanding = ticket.getOutstandingAmount() != null
                                ? ticket.getOutstandingAmount()
                                : invoiceTotal.subtract(collected).max(BigDecimal.ZERO);

                if (ticket.getEffectiveDiscountAmount().signum() > 0) {
            addTotalRow(
                    totalsTable,
                    "ARA TOPLAM:",
                    String.format("%.2f ₺", ticket.getEffectiveSubtotal()));
            String discountLabel =
                    "PERCENT".equals(ticket.getDiscountType())
                            ? "İSKONTO (%"
                                    + ticket.getDiscountValue().stripTrailingZeros().toPlainString()
                                    + "):"
                            : "İSKONTO:";
            addTotalRow(
                    totalsTable,
                    discountLabel,
                    String.format("-%.2f ₺", ticket.getEffectiveDiscountAmount()));
                }
                addTotalRow(totalsTable, "FİŞ TOPLAMI:", String.format("%.2f ₺", invoiceTotal));
                addTotalRow(totalsTable, "TAHSİL EDİLEN:", String.format("%.2f ₺", collected));
                BigDecimal organizationAmount = ticket.getBillingPartyAmount() == null
                                ? BigDecimal.ZERO : ticket.getBillingPartyAmount();
                if (organizationAmount.signum() > 0) {
            addTotalRow(totalsTable, "KURUM CARİSİ:", String.format("%.2f ₺", organizationAmount));
            addTotalRow(
                    totalsTable,
                    "MÜŞTERİ CARİSİ:",
                    String.format(
                            "%.2f ₺",
                            outstanding.subtract(organizationAmount).max(BigDecimal.ZERO)));
                } else {
            addTotalRow(totalsTable, "KALAN / CARİ:", String.format("%.2f ₺", outstanding));
                }
                if (warranty) {
                        addTotalRow(totalsTable, "KAPANIŞ ŞEKLİ:", "GARANTİ KAPSAMINDA");
                } else if (ticket.getBillingParty() != null) {
            addTotalRow(
                    totalsTable,
                    "ÖDEME SORUMLUSU:",
                    ticket.getBillingParty().getDisplayName() + " (CARİYE AKTARILDI)");
                }

                document.add(totalsTable);
        }

        private void addCellToTable(PdfPTable table, String text, boolean isHeader, int alignment) {
                PdfPCell cell = new PdfPCell(new Phrase(text, isHeader ? SMALL_BOLD_FONT : SMALL_FONT));
                cell.setHorizontalAlignment(alignment);
                cell.setPadding(5);
                cell.setBorderColor(Color.LIGHT_GRAY);
                if (isHeader) {
                        cell.setBackgroundColor(new Color(240, 240, 240));
                }
                table.addCell(cell);
        }

        private void addTotalRow(PdfPTable table, String label, String value) {
                PdfPCell c1 = new PdfPCell(new Phrase(label, SMALL_BOLD_FONT));
                c1.setBorder(Rectangle.NO_BORDER);
                c1.setHorizontalAlignment(Element.ALIGN_RIGHT);
                c1.setPadding(2);

                PdfPCell c2 = new PdfPCell(new Phrase(value, SMALL_FONT));
                c2.setBorder(Rectangle.BOX);
                c2.setBorderColor(Color.LIGHT_GRAY);
                c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
                c2.setPadding(2);

                table.addCell(c1);
                table.addCell(c2);
        }

        private void addSignatureSection(Document document, User technician, Customer customer,
                        ServiceTicket ticket) throws DocumentException {
                PdfPTable table = new PdfPTable(2);
                table.setWidthPercentage(100);
                table.setSpacingBefore(40);
                table.setWidths(new float[] { 1f, 1f });

                // Technician Signature
                PdfPCell techCell = new PdfPCell();
                techCell.setBorder(Rectangle.NO_BORDER);
                techCell.setHorizontalAlignment(Element.ALIGN_LEFT);
                techCell.setMinimumHeight(80f);

                // Try to load signature image
                boolean signatureLoaded = false;
                if (technician != null && technician.getSignaturePath() != null
                                && !technician.getSignaturePath().isEmpty()) {
                        try {
                                java.nio.file.Path path = java.nio.file.Paths.get("uploads",
                                                technician.getSignaturePath());
                                if (java.nio.file.Files.exists(path)) {
                                        Image signatureImg = Image.getInstance(path.toAbsolutePath().toString());
                                        signatureImg.scaleToFit(150, 50); // Max signature size
                                        techCell.addElement(signatureImg);
                                        signatureLoaded = true;
                                }
                        } catch (Exception e) {
                                // If signature image fails, fall back to text
                        }
                }

                // Add technician name (always shown)
                String techName = technician != null && technician.getFullName() != null
                                ? technician.getFullName()
                                : "";

                // If no signature image, add a line for handwritten signature
                if (!signatureLoaded) {
                        Paragraph techLine = new Paragraph("_______________________", NORMAL_FONT);
                        techLine.setSpacingBefore(3);
                        techCell.addElement(techLine);
                }

                // Add technician name below signature
                Paragraph techNameP = new Paragraph(techName, NORMAL_FONT);
                techNameP.setSpacingBefore(5);
                techCell.addElement(techNameP);

                Paragraph techSigP = new Paragraph("Teknisyen İmzası", SMALL_FONT);
                techSigP.setSpacingBefore(2);
                techCell.addElement(techSigP);
                table.addCell(techCell);

                // Customer Signature
                PdfPCell custCell = new PdfPCell();
                custCell.setBorder(Rectangle.NO_BORDER);
                custCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                custCell.setMinimumHeight(80f);

                boolean customerSignatureLoaded = false;
                if (ticket != null && ticket.getCompanyId() != null) {
                        try {
                java.nio.file.Path customerSigPath =
                        ticket.getCustomerSignaturePath() != null
                                ? java.nio.file.Paths.get(
                                        "uploads", ticket.getCustomerSignaturePath())
                                : java.nio.file.Paths.get(
                                        "uploads",
                                        "signatures",
                                        ticket.getCompanyId().toString(),
                                        ticket.getId() + ".png");
                                if (java.nio.file.Files.exists(customerSigPath)) {
                                        Image customerSigImg = Image.getInstance(
                                                        customerSigPath.toAbsolutePath().toString());
                                        customerSigImg.scaleToFit(150, 50);
                                        customerSigImg.setAlignment(Element.ALIGN_RIGHT);
                                        custCell.addElement(customerSigImg);
                                        customerSignatureLoaded = true;
                                }
                        } catch (Exception e) {
                                // fall back to signature line
                        }
                }

        String custName = customer != null && customer.getName() != null ? customer.getName() : "";
                if (!customerSignatureLoaded) {
                        Paragraph pCust = new Paragraph(custName, NORMAL_FONT);
                        pCust.setAlignment(Element.ALIGN_RIGHT);
                        custCell.addElement(pCust);

                        Paragraph custLine = new Paragraph("_______________________", NORMAL_FONT);
                        custLine.setAlignment(Element.ALIGN_RIGHT);
                        custLine.setSpacingBefore(3);
                        custCell.addElement(custLine);
                } else {
                        Paragraph pCust = new Paragraph(custName, NORMAL_FONT);
                        pCust.setAlignment(Element.ALIGN_RIGHT);
                        pCust.setSpacingBefore(5);
                        custCell.addElement(pCust);
                }

                Paragraph pSign = new Paragraph("Müşteri İmzası", SMALL_FONT);
                pSign.setAlignment(Element.ALIGN_RIGHT);
                pSign.setSpacingBefore(2);
                custCell.addElement(pSign);
                table.addCell(custCell);

                document.add(table);
        }

    private void addFooterSection(Document document, ServiceTicket ticket, ServiceFormWarrantyText warranty)
            throws DocumentException {
                Paragraph footer = new Paragraph();
                footer.setSpacingBefore(25);
                footer.setAlignment(Element.ALIGN_LEFT);

                footer.add(new Chunk("GARANTİ VE BİLGİLENDİRME\n\n", SMALL_BOLD_FONT));
                for (String line : warranty.entries())
                        footer.add(new Chunk("• " + line + "\n", SMALL_BOLD_FONT));

                Font bulletFont = new Font(interBaseFont, 7, Font.NORMAL, Color.DARK_GRAY);

        if (!warranty.fallback().isEmpty())
                footer.add(new Chunk("• " + warranty.fallback() + "\n", bulletFont));
        if (!Boolean.TRUE.equals(ticket.getItemizedWarrantyTerms()))
                footer.add(new Chunk("• Değiştirilen arızalı parça servis tarafından iade alınır.\n", bulletFont));
        footer.add(
                new Chunk(
                        "• Garantinin geçerli olabilmesi için bu belgenin ibrazı şarttır.\n",
                        bulletFont));
        footer.add(
                new Chunk(
                        "• 45 gün içinde alınmayan ürünlerden servisimiz sorumlu değildir.\n",
                        bulletFont));
        footer.add(
                new Chunk(
                        "• Mamülün yanlış kullanıldığı veya servisimiz dışında kimseler tarafından"
                            + " müdahale edilmesi halinde garanti geçerli değildir. Yapılan işlem"
                            + " müşterinin isteği ve onayı ile yapılmıştır.\n",
                        bulletFont));
                footer.add(new Chunk("• Bu belge fatura, fiş vs. yerine geçmez.", bulletFont));

                document.add(footer);
        }

        /**
         * Generate Proposal PDF with items table and signature
         */
        public byte[] generateProposalForm(Long proposalId, Long companyId) {
                try {
            Proposal proposal =
                    proposalRepository
                            .findByIdAndCompanyId(proposalId, companyId)
                            .orElseThrow(
                                    () -> new RuntimeException("Teklif bulunamadı: " + proposalId));

            Customer customer =
                    customerRepository
                            .findById(proposal.getCustomerId())
                            .orElseThrow(() -> new RuntimeException("Müşteri bulunamadı"));

            Company company =
                    companyRepository
                            .findById(proposal.getCompanyId())
                            .orElseThrow(() -> new RuntimeException("Şirket bulunamadı"));

                        User preparedBy = null;
                        if (proposal.getPreparedById() != null) {
                                preparedBy = userRepository.findById(proposal.getPreparedById()).orElse(null);
                        }

                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        Document document = new Document(PageSize.A4, 50, 50, 50, 50);
                        PdfWriter.getInstance(document, baos);
                        document.open();

                        // Header
                        addProposalHeader(document, company, proposal);

                        // Customer Info
                        addProposalCustomerSection(document, customer, company);

                        // Items Table
                        addProposalItemsTable(document, proposal);

                        // Totals
                        addProposalTotals(document, proposal);

                        // Notes
                        if (proposal.getNote() != null && !proposal.getNote().isEmpty()) {
                                document.add(new Paragraph("\n"));
                                Paragraph noteLabel = new Paragraph("Notlar:", SECTION_FONT);
                                document.add(noteLabel);
                                Paragraph noteText = new Paragraph(proposal.getNote(), NORMAL_FONT);
                                document.add(noteText);
                        }

                        // Validity
                        if (proposal.getValidUntil() != null) {
                                document.add(new Paragraph("\n"));
                                Paragraph validity = new Paragraph("Bu teklif " +
                                                proposal.getValidUntil().format(DATE_FORMAT)
                                                + " tarihine kadar geçerlidir.", SMALL_FONT);
                                document.add(validity);
                        }

                        // Signature Section
                        addProposalSignatureSection(document, preparedBy, customer);

                        document.close();
                        return baos.toByteArray();

                } catch (Exception e) {
                        throw new RuntimeException("PDF oluşturma hatası: " + e.getMessage(), e);
                }
        }

        private void addProposalHeader(Document document, Company company, Proposal proposal) throws DocumentException {
                PdfPTable headerTable = new PdfPTable(2);
                headerTable.setWidthPercentage(100);
                headerTable.setWidths(new float[] { 1f, 1f });

                // Left: Logo
                PdfPCell logoCell = new PdfPCell();
                logoCell.setBorder(Rectangle.NO_BORDER);
                logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

                if (company.getLogoPath() != null && !company.getLogoPath().isEmpty()) {
                        try {
                java.nio.file.Path path = java.nio.file.Paths.get("uploads", company.getLogoPath());
                                if (java.nio.file.Files.exists(path)) {
                                        Image logo = Image.getInstance(path.toAbsolutePath().toString());
                                        logo.scaleToFit(120, 60);
                                        logoCell.addElement(logo);
                                }
                        } catch (Exception e) {
                                // Ignore if logo fails
                        }
                }
                headerTable.addCell(logoCell);

                // Right: Proposal No and Date
                PdfPCell infoCell = new PdfPCell();
                infoCell.setBorder(Rectangle.NO_BORDER);
                infoCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                Paragraph idP = new Paragraph("No: T-" + proposal.getId(), NORMAL_FONT);
                idP.setAlignment(Element.ALIGN_RIGHT);
                infoCell.addElement(idP);
        Paragraph dateP =
                new Paragraph(
                        "Tarih: " + java.time.LocalDate.now().format(DATE_FORMAT), NORMAL_FONT);
                dateP.setAlignment(Element.ALIGN_RIGHT);
                infoCell.addElement(dateP);
                headerTable.addCell(infoCell);

                document.add(headerTable);
                document.add(new Paragraph("\n"));

                // Centered Title
                String titleText = proposal.getTitle() != null && !proposal.getTitle().isEmpty()
                                ? proposal.getTitle()
                                : "TEKLİF";
                Paragraph title = new Paragraph(titleText, HEADER_FONT);
                title.setAlignment(Element.ALIGN_CENTER);
                document.add(title);
                document.add(new Paragraph("\n"));
        }

        private void addProposalCustomerSection(Document document, Customer customer, Company company)
                        throws DocumentException {
                PdfPTable table = new PdfPTable(2);
                table.setWidthPercentage(100);
                table.setSpacingBefore(10);
                table.setWidths(new float[] { 1f, 1f });

                // Left: Company Info
                PdfPCell companyCell = new PdfPCell();
                companyCell.setBorder(Rectangle.NO_BORDER);
                companyCell.addElement(new Paragraph("Firma Bilgileri:", SECTION_FONT));
                companyCell.addElement(new Paragraph(company.getName(), NORMAL_FONT));
                if (company.getAddress() != null) {
                        companyCell.addElement(new Paragraph(company.getAddress(), SMALL_FONT));
                }
                if (company.getPhone() != null) {
            companyCell.addElement(new Paragraph("Tel: " + company.getPhone(), SMALL_FONT));
                }
                if (company.getEmail() != null) {
                        companyCell.addElement(new Paragraph(company.getEmail(), SMALL_FONT));
                }
                table.addCell(companyCell);

                // Right: Customer Info
                PdfPCell customerCell = new PdfPCell();
                customerCell.setBorder(Rectangle.NO_BORDER);
                customerCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                Paragraph custLabel = new Paragraph("Müşteri Bilgileri:", SECTION_FONT);
                custLabel.setAlignment(Element.ALIGN_RIGHT);
                customerCell.addElement(custLabel);
                Paragraph custName = new Paragraph(customer.getName(), NORMAL_FONT);
                custName.setAlignment(Element.ALIGN_RIGHT);
                customerCell.addElement(custName);
                if (customer.getAddress() != null) {
                        Paragraph custAddr = new Paragraph(customer.getAddress(), SMALL_FONT);
                        custAddr.setAlignment(Element.ALIGN_RIGHT);
                        customerCell.addElement(custAddr);
                }
                if (customer.getPhone() != null) {
            Paragraph custPhone = new Paragraph("Tel: " + customer.getPhone(), SMALL_FONT);
                        custPhone.setAlignment(Element.ALIGN_RIGHT);
                        customerCell.addElement(custPhone);
                }
                table.addCell(customerCell);

                document.add(table);
                document.add(new Paragraph("\n"));
        }

        private void addProposalItemsTable(Document document, Proposal proposal) throws DocumentException {
                Paragraph label = new Paragraph("Teklif Kalemleri:", SECTION_FONT);
                document.add(label);

                PdfPTable table = new PdfPTable(4);
                table.setWidthPercentage(100);
                table.setSpacingBefore(5);
                table.setWidths(new float[] { 2.8f, 0.7f, 1.8f, 1.8f });
                table.setHeaderRows(1);

                // Header
                String[] headers = { "Açıklama", "Adet", "Birim Fiyat", "Tutar" };
                for (String h : headers) {
                        PdfPCell headerCell = new PdfPCell(new Phrase(h, SMALL_BOLD_FONT));
                        headerCell.setBackgroundColor(new Color(2, 10, 85));
                        headerCell.setPadding(8);
                        headerCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                        headerCell.setPhrase(new Phrase(h, new Font(interBaseFont, 9, Font.BOLD, Color.WHITE)));
                        table.addCell(headerCell);
                }

                // Items
                boolean alternate = false;
                for (ProposalItem item : proposal.getItems()) {
                        Color bgColor = alternate ? new Color(248, 249, 250) : Color.WHITE;
                        alternate = !alternate;

                        var fx = item.getUnitFx();
                        Phrase description = new Phrase(item.getDescription(), NORMAL_FONT);
                        if (fx != null) {
                                description.add(new Chunk("\nKur: 1 " + fx.getCurrency() + " = "
                                        + formatQuantity(fx.getRate()) + " TL", SMALL_FONT));
                        }
                        PdfPCell descCell = new PdfPCell(description);
                        descCell.setBackgroundColor(bgColor);
                        descCell.setPadding(6);
                        table.addCell(descCell);

                        PdfPCell qtyCell = new PdfPCell(new Phrase(String.valueOf(item.getQuantity()), NORMAL_FONT));
                        qtyCell.setBackgroundColor(bgColor);
                        qtyCell.setPadding(6);
                        qtyCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                        table.addCell(qtyCell);

                        PdfPCell priceCell = new PdfPCell(proposalPrice(fx, 1, item.getUnitPrice()));
                        priceCell.setBackgroundColor(bgColor);
                        priceCell.setPadding(6);
                        priceCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                        table.addCell(priceCell);

                        PdfPCell totalCell = new PdfPCell(proposalPrice(fx, item.getQuantity(), item.getTotalPrice()));
                        totalCell.setBackgroundColor(bgColor);
                        totalCell.setPadding(6);
                        totalCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                        table.addCell(totalCell);
                }

                document.add(table);
        }

        private Phrase proposalPrice(FxPrice fx, int quantity, BigDecimal lira) {
                if (fx == null) return new Phrase(formatCurrency(lira), NORMAL_FONT);
                var amount = fx.getAmount().multiply(BigDecimal.valueOf(quantity));
                var price = new Phrase(String.format(Locale.forLanguageTag("tr-TR"), "%,.2f %s",
                        amount, fx.getCurrency()), NORMAL_FONT);
                price.add(new Chunk("\n" + formatCurrency(lira), SMALL_FONT));
                return price;
        }

        private void addProposalTotals(Document document, Proposal proposal) throws DocumentException {
                PdfPTable table = new PdfPTable(2);
                table.setWidthPercentage(50);
                table.setHorizontalAlignment(Element.ALIGN_RIGHT);
                table.setSpacingBefore(10);
                table.setWidths(new float[] { 1f, 1f });

                java.math.BigDecimal subtotal = proposal.getItems().stream()
                                .map(ProposalItem::getTotalPrice)
                                .filter(p -> p != null)
                                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);

                java.math.BigDecimal taxRate = proposal.getTaxRate() != null ? proposal.getTaxRate()
                                : new java.math.BigDecimal("20");
                java.math.BigDecimal discount = proposal.getDiscount() != null ? proposal.getDiscount()
                                : java.math.BigDecimal.ZERO;
        java.math.BigDecimal taxAmount =
                subtotal.multiply(taxRate)
                        .divide(new java.math.BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP);
                java.math.BigDecimal total = subtotal.add(taxAmount).subtract(discount);

                addProposalTotalRow(table, "Ara Toplam:", formatCurrency(subtotal));
        addProposalTotalRow(table, "KDV (%" + taxRate.intValue() + "):", formatCurrency(taxAmount));
                if (discount.compareTo(java.math.BigDecimal.ZERO) > 0) {
                        addProposalTotalRow(table, "İndirim:", "-" + formatCurrency(discount));
                }

                // Total row with bold
                PdfPCell labelCell = new PdfPCell(new Phrase("TOPLAM:", SECTION_FONT));
                labelCell.setBorder(Rectangle.TOP);
                labelCell.setPadding(5);
                table.addCell(labelCell);

                PdfPCell valueCell = new PdfPCell(new Phrase(formatCurrency(total), SECTION_FONT));
                valueCell.setBorder(Rectangle.TOP);
                valueCell.setPadding(5);
                valueCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                table.addCell(valueCell);

                document.add(table);
        }

        private void addProposalTotalRow(PdfPTable table, String label, String value) {
                PdfPCell labelCell = new PdfPCell(new Phrase(label, NORMAL_FONT));
                labelCell.setBorder(Rectangle.NO_BORDER);
                labelCell.setPadding(3);
                table.addCell(labelCell);

                PdfPCell valueCell = new PdfPCell(new Phrase(value, NORMAL_FONT));
                valueCell.setBorder(Rectangle.NO_BORDER);
                valueCell.setPadding(3);
                valueCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                table.addCell(valueCell);
        }

        private void addProposalSignatureSection(Document document, User preparedBy, Customer customer)
                        throws DocumentException {
                PdfPTable table = new PdfPTable(2);
                table.setWidthPercentage(100);
                table.setSpacingBefore(40);
                table.setWidths(new float[] { 1f, 1f });

                // Prepared By Signature
                PdfPCell prepCell = new PdfPCell();
                prepCell.setBorder(Rectangle.NO_BORDER);
                prepCell.setMinimumHeight(80f);

                boolean signatureLoaded = false;
                if (preparedBy != null && preparedBy.getSignaturePath() != null
                                && !preparedBy.getSignaturePath().isEmpty()) {
                        try {
                                java.nio.file.Path path = java.nio.file.Paths.get("uploads",
                                                preparedBy.getSignaturePath());
                                if (java.nio.file.Files.exists(path)) {
                                        Image signatureImg = Image.getInstance(path.toAbsolutePath().toString());
                                        signatureImg.scaleToFit(150, 50);
                                        prepCell.addElement(signatureImg);
                                        signatureLoaded = true;
                                }
                        } catch (Exception e) {
                        }
                }

                if (!signatureLoaded) {
                        prepCell.addElement(new Paragraph("_______________________", NORMAL_FONT));
                }

                String prepName = preparedBy != null && preparedBy.getFullName() != null ? preparedBy.getFullName()
                                : "";
                Paragraph prepNameP = new Paragraph(prepName, NORMAL_FONT);
                prepNameP.setSpacingBefore(5);
                prepCell.addElement(prepNameP);
                prepCell.addElement(new Paragraph("Hazırlayan", SMALL_FONT));
                table.addCell(prepCell);

                // Customer Approval
                PdfPCell custCell = new PdfPCell();
                custCell.setBorder(Rectangle.NO_BORDER);
                custCell.setMinimumHeight(80f);
                custCell.setHorizontalAlignment(Element.ALIGN_RIGHT);

        String custName = customer != null && customer.getName() != null ? customer.getName() : "";
                Paragraph custNameP = new Paragraph(custName, NORMAL_FONT);
                custNameP.setAlignment(Element.ALIGN_RIGHT);
                custCell.addElement(custNameP);

                Paragraph custLine = new Paragraph("_______________________", NORMAL_FONT);
                custLine.setAlignment(Element.ALIGN_RIGHT);
                custLine.setSpacingBefore(3);
                custCell.addElement(custLine);

                Paragraph custLabel = new Paragraph("Müşteri Onayı", SMALL_FONT);
                custLabel.setAlignment(Element.ALIGN_RIGHT);
                custLabel.setSpacingBefore(2);
                custCell.addElement(custLabel);
                table.addCell(custCell);

                document.add(table);
        }

        private String formatCurrency(java.math.BigDecimal amount) {
                if (amount == null)
                        return "0,00 ₺";
                return String.format(Locale.forLanguageTag("tr-TR"), "%,.2f ₺", amount);
        }

        private String formatQuantity(BigDecimal quantity) {
                if (quantity == null) return "0";
                return quantity.stripTrailingZeros().toPlainString().replace('.', ',');
        }

        private String unitLabel(InventoryUnit unit) {
                if (unit == null) return "adet";
                return switch (unit) {
                        case ADET -> "adet";
                        case KG -> "kg";
                        case GRAM -> "gr";
                        case METRE -> "m";
                        case LITRE -> "lt";
                };
        }

        private BigDecimal calculateTicketPartsCost(ServiceTicket ticket) {
        return serviceUsedPartRepository.findByServiceTicketId(ticket.getId()).stream()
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

        private BigDecimal calculateCurrentAccountTransfer(ServiceTicket ticket) {
                if (ticket.getPaymentMethod() == PaymentMethod.WARRANTY && ticket.getBillingParty() == null) {
                        return BigDecimal.ZERO;
                }
                if (ticket.getOutstandingAmount() != null) {
                        return ticket.getOutstandingAmount().max(BigDecimal.ZERO);
                }
                if (ticket.getPaymentMethod() == PaymentMethod.CURRENT_ACCOUNT) {
                        return ticket.getEffectiveInvoiceTotal();
                }
                return BigDecimal.ZERO;
        }

        // ========== MONTHLY FINANCIAL REPORTS ==========

        public List<com.pusula.backend.dto.MonthlySummaryDTO> getMonthlyArchives(Long companyId) {
                List<ServiceTicket> completedTickets = ticketRepository.findAll().stream()
                                .filter(st -> st.getCompanyId().equals(companyId))
                                .filter(st -> st.getStatus() != null
                                                && st.getStatus().equals(ServiceTicket.TicketStatus.COMPLETED))
                                .collect(java.util.stream.Collectors.toList());

                // Profitability recognizes the service sale once, when the work is completed.
                List<ServiceTicket> salesTickets = completedTickets.stream()
                                .filter(st -> !st.isCurrentAccountPayment())
                                .filter(st -> st.getEffectiveCompletedAt() != null)
                                .collect(java.util.stream.Collectors.toList());

                // Cash reporting recognizes money only on its actual collection date.
                List<ServiceTicket> collectionTickets = completedTickets.stream()
                                .filter(st -> !st.isCurrentAccountPayment())
                                .filter(st -> st.getEffectiveCollectionDate() != null)
                                .collect(java.util.stream.Collectors.toList());

                List<FinancialTransaction> currentAccountCollectionMovements = financialTransactionRepository
                                .findByCompanyIdAndStatusAndCategory(companyId,
                                                FinancialTransaction.Status.POSTED,
                                                FinancialTransaction.Category.CURRENT_ACCOUNT_COLLECTION);

                List<Expense> allExpenses = expenseRepository.findByCompanyId(companyId);

                Map<java.time.YearMonth, List<ServiceTicket>> salesByMonth = salesTickets.stream()
                                .collect(java.util.stream.Collectors.groupingBy(
                                                st -> java.time.YearMonth.from(st.getEffectiveCompletedAt())));

                Map<java.time.YearMonth, List<ServiceTicket>> collectionsByMonth = collectionTickets.stream()
                                .collect(java.util.stream.Collectors.groupingBy(
                                                st -> java.time.YearMonth.from(st.getEffectiveCollectionDate())));

                Map<java.time.YearMonth, List<FinancialTransaction>> currentAccountCollectionsByMonth =
                                currentAccountCollectionMovements.stream()
                                                .collect(java.util.stream.Collectors.groupingBy(
                                                                movement -> java.time.YearMonth.from(
                                                                                movement.getEffectiveDate())));

                // Group expenses by month
                Map<java.time.YearMonth, List<Expense>> expensesByMonth = allExpenses.stream()
                                .collect(java.util.stream.Collectors.groupingBy(
                                                e -> java.time.YearMonth.from(e.getDate())));

                // Collect all months that have any data
                java.util.Set<java.time.YearMonth> allMonths = new java.util.TreeSet<>();
                allMonths.addAll(salesByMonth.keySet());
                allMonths.addAll(collectionsByMonth.keySet());
                allMonths.addAll(currentAccountCollectionsByMonth.keySet());
                allMonths.addAll(expensesByMonth.keySet());

        DateTimeFormatter turkishFormat =
                DateTimeFormatter.ofPattern("MMMM yyyy", new Locale("tr", "TR"));

                List<com.pusula.backend.dto.MonthlySummaryDTO> summaries = new ArrayList<>();

                for (java.time.YearMonth month : allMonths) {
                        List<ServiceTicket> monthSales = salesByMonth.getOrDefault(month,
                                        java.util.Collections.emptyList());
                        BigDecimal ticketIncome = monthSales
                                        .stream()
                                        .map(ServiceTicket::getEffectiveInvoiceTotal)
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                        BigDecimal currentAccountTransferred = monthSales.stream()
                                        .map(this::calculateCurrentAccountTransfer)
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                        List<ServiceTicket> monthCollections = collectionsByMonth
                                        .getOrDefault(month, java.util.Collections.emptyList());

                        BigDecimal cashCardCollections = monthCollections.stream()
                                        .filter(st -> !st.isCurrentAccountPayment())
                                        .map(ServiceTicket::getCollectedAmount)
                                        .filter(java.util.Objects::nonNull)
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                        BigDecimal currentAccountCollections = currentAccountCollectionsByMonth
                                        .getOrDefault(month, java.util.Collections.emptyList())
                                        .stream()
                                        .map(FinancialTransaction::getAmount)
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                        BigDecimal partsCost = monthSales
                                        .stream()
                                        .filter(ServiceTicket::usesStructuredPricing)
                                        .map(this::calculateTicketPartsCost)
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                        // Get all expenses for this month
                        List<Expense> monthExpenses = expensesByMonth.getOrDefault(month,
                                        java.util.Collections.emptyList());

                        // Separate DEVICE_SALE (income) from regular expenses
                        BigDecimal deviceSaleIncome = monthExpenses.stream()
                                        .filter(e -> com.pusula.backend.entity.ExpenseCategory.DEVICE_SALE
                                                        .equals(e.getCategory()))
                                        .map(e -> e.getAmount().negate()) // Stored as negative, convert to positive
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                        BigDecimal immediateDeviceSaleCollections = monthExpenses.stream()
                                        .filter(e -> ExpenseCategory.DEVICE_SALE.equals(e.getCategory()))
                                        .filter(this::isImmediateDeviceSale)
                                        .map(e -> e.getAmount().negate())
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                        BigDecimal deviceSalesTransferredToCurrentAccount = monthExpenses.stream()
                                        .filter(e -> ExpenseCategory.DEVICE_SALE.equals(e.getCategory()))
                                        .filter(e -> e.getPaymentMethod() == PaymentMethod.CURRENT_ACCOUNT)
                                        .map(e -> e.getAmount().negate())
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                        currentAccountTransferred = currentAccountTransferred
                                        .add(deviceSalesTransferredToCurrentAccount);

                        BigDecimal serviceCashExpenses = monthExpenses.stream()
                                        .filter(e -> !com.pusula.backend.entity.ExpenseCategory.DEVICE_SALE
                                                        .equals(e.getCategory()))
                                        .filter(e -> expenseTreatmentOf(e) == ExpenseTreatment.SERVICE_DIRECT_EXPENSE)
                                        .map(Expense::getAmount)
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                        BigDecimal otherOperatingExpenses = monthExpenses.stream()
                                        .filter(e -> !com.pusula.backend.entity.ExpenseCategory.DEVICE_SALE
                                                        .equals(e.getCategory()))
                                        .filter(e -> expenseTreatmentOf(e) == ExpenseTreatment.OPERATING_EXPENSE)
                                        .map(Expense::getAmount)
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                        BigDecimal cashOnlyExpenses = monthExpenses.stream()
                                        .filter(e -> !com.pusula.backend.entity.ExpenseCategory.DEVICE_SALE
                                                        .equals(e.getCategory()))
                                        .filter(e -> expenseTreatmentOf(e) == ExpenseTreatment.CASH_ONLY)
                                        .map(Expense::getAmount)
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                        BigDecimal totalIncome = ticketIncome.add(deviceSaleIncome);
                        BigDecimal totalCollected = cashCardCollections
                                        .add(currentAccountCollections)
                                        .add(immediateDeviceSaleCollections);
                        BigDecimal serviceDirectCost = partsCost.add(serviceCashExpenses);
                        BigDecimal totalProfitExpenses = serviceDirectCost.add(otherOperatingExpenses);
                        BigDecimal otherCashExpenses = otherOperatingExpenses.add(cashOnlyExpenses);
                        BigDecimal totalCashExpenses = serviceCashExpenses.add(otherCashExpenses);

                        summaries.add(com.pusula.backend.dto.MonthlySummaryDTO.builder()
                                        .period(month.toString())
                                        .displayPeriod(month.atDay(1).format(turkishFormat))
                                        .totalIncome(totalIncome)
                                        .totalDiscounts(monthSales.stream().map(ServiceTicket::getEffectiveDiscountAmount)
                                                        .reduce(BigDecimal.ZERO, BigDecimal::add))
                                        .currentAccountTransferred(currentAccountTransferred)
                                        .cashCardCollections(cashCardCollections)
                                        .currentAccountCollections(currentAccountCollections)
                                        .otherCashIncome(immediateDeviceSaleCollections)
                                        .totalCollected(totalCollected)
                                        .serviceDirectCost(serviceDirectCost)
                                        .otherOperatingExpenses(otherOperatingExpenses)
                                        .totalProfitExpenses(totalProfitExpenses)
                                        .serviceCashExpenses(serviceCashExpenses)
                                        .otherCashExpenses(otherCashExpenses)
                                        .totalCashExpenses(totalCashExpenses)
                                        .totalExpense(totalProfitExpenses)
                                        .netProfit(totalIncome.subtract(totalProfitExpenses))
                                        .netCash(totalCollected.subtract(totalCashExpenses))
                                        .carryOver(BigDecimal.ZERO) // Will be calculated below
                                        .build());
                }

                // Sort chronologically (oldest first) to calculate carryOver
                summaries.sort(Comparator.comparing(com.pusula.backend.dto.MonthlySummaryDTO::getPeriod));

                // Calculate cumulative carryOver
                BigDecimal cumulativeCarryOver = BigDecimal.ZERO;
                BigDecimal cumulativeCash = BigDecimal.ZERO;
                for (com.pusula.backend.dto.MonthlySummaryDTO summary : summaries) {
                        summary.setCarryOver(cumulativeCarryOver);
                        cumulativeCarryOver = cumulativeCarryOver.add(summary.getNetProfit());
                        summary.setClosingCumulativeProfit(cumulativeCarryOver);
                        summary.setOpeningCashBalance(cumulativeCash);
                        cumulativeCash = cumulativeCash.add(summary.getNetCash());
                        summary.setClosingCashBalance(cumulativeCash);
                }

                // Reverse to show newest first
                summaries.sort(Comparator.comparing(com.pusula.backend.dto.MonthlySummaryDTO::getPeriod).reversed());
                return summaries;
        }

        private ExpenseTreatment expenseTreatmentOf(Expense expense) {
                return expense.getFinancialTreatment() != null
                                ? expense.getFinancialTreatment()
                                : ExpenseTreatment.OPERATING_EXPENSE;
        }

        /** Legacy device-sale rows have no payment method and were cash-only. */
        private boolean isImmediateDeviceSale(Expense expense) {
                return expense.getPaymentMethod() == null
                                || expense.getPaymentMethod() == PaymentMethod.CASH
                                || expense.getPaymentMethod() == PaymentMethod.CREDIT_CARD;
        }

        public byte[] generateMonthlyPDF(java.time.YearMonth period, Long companyId) throws DocumentException {
                Document document = new Document(PageSize.A4, 50, 50, 50, 50);
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                PdfWriter.getInstance(document, baos);
                document.open();

        DateTimeFormatter turkishFormat =
                DateTimeFormatter.ofPattern("MMMM yyyy", new Locale("tr", "TR"));
                String displayPeriod = period.atDay(1).format(turkishFormat);

                Paragraph title = new Paragraph("AYLIK FİNANSAL RAPOR", HEADER_FONT);
                title.setAlignment(Element.ALIGN_CENTER);
                document.add(title);

                Paragraph periodPara = new Paragraph(displayPeriod.toUpperCase(), SECTION_FONT);
                periodPara.setAlignment(Element.ALIGN_CENTER);
                periodPara.setSpacingAfter(20);
                document.add(periodPara);

                java.time.LocalDate startDate = period.atDay(1);
                java.time.LocalDate endDate = period.atEndOfMonth();

                // Use direct ticket/expense queries instead of DailyClosing
                List<ServiceTicket> allCompletedTickets = ticketRepository.findAll().stream()
                                .filter(st -> st.getCompanyId().equals(companyId))
                                .filter(st -> st.getStatus() != null
                                                && st.getStatus().equals(ServiceTicket.TicketStatus.COMPLETED))
                                .collect(java.util.stream.Collectors.toList());

                List<ServiceTicket> completedTickets = allCompletedTickets.stream()
                                .filter(st -> !st.isCurrentAccountPayment())
                                .filter(st -> st.getEffectiveCompletedAt() != null &&
                                                !st.getEffectiveCompletedAt().toLocalDate().isBefore(startDate) &&
                                                !st.getEffectiveCompletedAt().toLocalDate().isAfter(endDate))
                                .collect(java.util.stream.Collectors.toList());

                List<Expense> expenses = expenseRepository.findByCompanyIdAndDateBetween(companyId, startDate, endDate);

                com.pusula.backend.dto.MonthlySummaryDTO monthlySummary = getMonthlyArchives(companyId).stream()
                                .filter(summary -> period.toString().equals(summary.getPeriod()))
                                .findFirst()
                                .orElseGet(() -> emptyMonthlySummary(period, displayPeriod));
                BigDecimal netProfit = monthlySummary.getNetProfit();
                document.add(createMonthlySummaryTable(monthlySummary));

                // DAILY LEDGER
                Paragraph ledgerTitle = new Paragraph("Günlük Kârlılık Detayı", SECTION_FONT);
                ledgerTitle.setSpacingBefore(20);
                document.add(ledgerTitle);

                Map<java.time.LocalDate, List<ServiceTicket>> salesByDate = completedTickets.stream()
                                .collect(java.util.stream.Collectors.groupingBy(
                                                ticket -> ticket.getEffectiveCompletedAt().toLocalDate()));

                Map<java.time.LocalDate, List<Expense>> expensesByDate = expenses.stream()
                                .filter(expense -> ExpenseCategory.DEVICE_SALE.equals(expense.getCategory())
                                                || expenseTreatmentOf(expense) != ExpenseTreatment.CASH_ONLY)
                                .collect(java.util.stream.Collectors.groupingBy(Expense::getDate));

                java.util.Set<java.time.LocalDate> activeDates = new java.util.TreeSet<>();
                activeDates.addAll(salesByDate.keySet());
                activeDates.addAll(expensesByDate.keySet());

                DateTimeFormatter dayFormatter = DateTimeFormatter.ofPattern("dd MMMM yyyy, EEEE",
                                new Locale("tr", "TR"));
                java.text.DecimalFormat currencyFormat = new java.text.DecimalFormat("#,##0.00");

                for (java.time.LocalDate date : activeDates) {
                        Paragraph dateHeader = new Paragraph(date.format(dayFormatter).toUpperCase(), SECTION_FONT);
                        dateHeader.setSpacingBefore(15);
                        dateHeader.setSpacingAfter(5);
                        document.add(dateHeader);

                        BigDecimal dailyIncome = BigDecimal.ZERO;
                        BigDecimal dailyProfitExpense = BigDecimal.ZERO;

                        List<ServiceTicket> dayTickets = salesByDate.getOrDefault(date,
                                        java.util.Collections.emptyList());
                        for (ServiceTicket ticket : dayTickets) {
                                String customerName = ticket.getCustomerId() != null
                                                ? customerRepository.findById(ticket.getCustomerId())
                                                                .map(Customer::getName)
                                                                .orElse("Bilinmiyor")
                                                : "Bilinmiyor";
                                String serviceDesc = ticket.getDescription() != null
                                                && !ticket.getDescription().isEmpty()
                                                                ? ticket.getDescription()
                                                                : "Servis Hizmeti";
                                BigDecimal amount = ticket.getEffectiveInvoiceTotal();
                                dailyIncome = dailyIncome.add(amount);

                                boolean warranty = ticket.getPaymentMethod() == PaymentMethod.WARRANTY
                                                && ticket.getBillingParty() == null;
                String saleLine =
                        warranty
                                ? String.format(
                                        "   Garanti Kapsamında: #%d - %s - %s → 0,00 ₺",
                                        ticket.getId(), customerName, serviceDesc)
                                : String.format(
                                        "   Satış / Ciro: #%d - %s - %s → %s ₺",
                                        ticket.getId(),
                                        customerName,
                                        serviceDesc,
                                        currencyFormat.format(amount));
                                Paragraph saleParagraph = new Paragraph(saleLine,
                                                new Font(interBaseFont, 10, Font.BOLD,
                                                                warranty ? ACCENT_ORANGE : ACCENT_GREEN));
                                saleParagraph.setIndentationLeft(10);
                                document.add(saleParagraph);

                                if (ticket.getEffectiveDiscountAmount().signum() > 0) {
                    Paragraph discountLine =
                            new Paragraph(
                                    "   Ara toplam: "
                                            + currencyFormat.format(ticket.getEffectiveSubtotal())
                                            + " ₺ | İskonto: -"
                                            + currencyFormat.format(
                                                    ticket.getEffectiveDiscountAmount())
                                            + " ₺ (yukarıdaki net satıştan düşülmüştür)",
                                    SMALL_FONT);
                                        discountLine.setIndentationLeft(10);
                                        document.add(discountLine);
                                }

                                BigDecimal currentAccountTransfer = calculateCurrentAccountTransfer(ticket);
                                if (currentAccountTransfer.signum() > 0) {
                                        String payerName = ticket.getBillingParty() != null
                                                        ? ticket.getBillingParty().getDisplayName() : customerName;
                    String line =
                            String.format(
                                    "   Cariye Aktarıldı: %s - %s → %s ₺",
                                    payerName,
                                    serviceDesc,
                                    currencyFormat.format(currentAccountTransfer));
                                        Paragraph accountLine = new Paragraph(line,
                                                        new Font(interBaseFont, 10, Font.BOLD, ACCENT_ORANGE));
                                        accountLine.setIndentationLeft(10);
                                        document.add(accountLine);
                                }

                                if (ticket.usesStructuredPricing()) {
                                        BigDecimal ticketPartsCost = calculateTicketPartsCost(ticket);
                                        if (ticketPartsCost.signum() > 0) {
                                                dailyProfitExpense = dailyProfitExpense.add(ticketPartsCost);
                        String costLine =
                                String.format(
                                        "   Satılan parça maliyeti: #%d → %s ₺",
                                        ticket.getId(), currencyFormat.format(ticketPartsCost));
                                                Font costFont = new Font(interBaseFont, 10, Font.NORMAL,
                                                                new Color(192, 0, 0));
                                                Paragraph costParagraph = new Paragraph(costLine, costFont);
                                                costParagraph.setIndentationLeft(10);
                                                document.add(costParagraph);
                                        }
                                }
                        }

                        List<Expense> dayExpenses = expensesByDate.getOrDefault(date,
                                        java.util.Collections.emptyList());
                        for (Expense expense : dayExpenses) {
                                if (ExpenseCategory.DEVICE_SALE.equals(expense.getCategory())) {
                                        BigDecimal saleAmount = expense.getAmount().negate();
                                        dailyIncome = dailyIncome.add(saleAmount);
                    String line =
                            String.format(
                                    "   Cihaz Satışı / Gelir: %s → %s ₺",
                                    expense.getDescription(), currencyFormat.format(saleAmount));
                                        Paragraph deviceSaleLine = new Paragraph(line,
                                                        new Font(interBaseFont, 10, Font.BOLD, ACCENT_GREEN));
                                        deviceSaleLine.setIndentationLeft(10);
                                        document.add(deviceSaleLine);
                                        continue;
                                }
                                String categoryName = getCategoryNameTurkish(expense.getCategory().name());
                                ExpenseTreatment treatment = expenseTreatmentOf(expense);
                                dailyProfitExpense = dailyProfitExpense.add(expense.getAmount());

                String treatmentLabel =
                        switch (treatment) {
                            case SERVICE_DIRECT_EXPENSE -> "Servis Doğrudan Gideri";
                            case CASH_ONLY -> "Gider"; // Filtered out from profitability reports.
                            case OPERATING_EXPENSE -> "Faaliyet Gideri";
                        };
                String line =
                        String.format(
                                "   %s: %s - %s → %s ₺",
                                treatmentLabel,
                                categoryName,
                                expense.getDescription(),
                                currencyFormat.format(expense.getAmount()));
                                Font redFont = new Font(interBaseFont, 10, Font.NORMAL, new Color(192, 0, 0));
                                Paragraph expenseLine = new Paragraph(line, redFont);
                                expenseLine.setIndentationLeft(10);
                                document.add(expenseLine);
                        }

                        BigDecimal dailyNet = dailyIncome.subtract(dailyProfitExpense);
            String netLabel =
                    dailyNet.compareTo(BigDecimal.ZERO) >= 0
                            ? "Günlük Net Kâr"
                            : "Günlük Net Zarar";

                        PdfPTable netTable = new PdfPTable(2);
                        netTable.setWidthPercentage(100);
                        netTable.setSpacingBefore(5);
                        netTable.setSpacingAfter(5);
                        netTable.setWidths(new float[] { 3f, 1f });

                        Color dailyNetColor = dailyNet.signum() >= 0 ? ACCENT_GREEN : ACCENT_RED;
                        Font dailyNetFont = new Font(interBaseFont, 8, Font.BOLD, dailyNetColor);
            PdfPCell labelCell = new PdfPCell(new Paragraph(netLabel + ":", dailyNetFont));
                        labelCell.setBorder(Rectangle.TOP);
                        labelCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                        labelCell.setBackgroundColor(new Color(240, 248, 255));
                        labelCell.setPadding(5);

                        String netSign = dailyNet.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "";
            PdfPCell amountCell =
                    new PdfPCell(
                            new Paragraph(
                                    netSign + currencyFormat.format(dailyNet) + " ₺",
                                    dailyNetFont));
                        amountCell.setBorder(Rectangle.TOP);
                        amountCell.setBackgroundColor(new Color(240, 248, 255));
                        amountCell.setPadding(5);
                        amountCell.setHorizontalAlignment(Element.ALIGN_RIGHT);

                        netTable.addCell(labelCell);
                        netTable.addCell(amountCell);

                        document.add(netTable);
                }

                // MONTHLY NET TOTAL - Grand Total
                Paragraph separator = new Paragraph(" ");
                separator.setSpacingBefore(20);
                document.add(separator);

                // Horizontal line
                PdfPTable separatorLine = new PdfPTable(1);
                separatorLine.setWidthPercentage(100);
                PdfPCell lineCell = new PdfPCell();
                lineCell.setBorder(Rectangle.TOP);
                lineCell.setBorderWidthTop(2f);
                lineCell.setFixedHeight(1f);
                separatorLine.addCell(lineCell);
                document.add(separatorLine);

                // Monthly net total
                String monthLabel = displayPeriod.toUpperCase();
                String netSign = netProfit.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "";
                String totalText = String.format("GENEL TOPLAM (%s): %s%s ₺",
                                monthLabel,
                                netSign,
                                currencyFormat.format(netProfit));

                Color totalColor = netProfit.compareTo(BigDecimal.ZERO) >= 0 ? new Color(0, 128, 0)
                                : new Color(192, 0, 0);

                Font totalFont = new Font(interBaseFont, 16, Font.BOLD, totalColor);
                Paragraph totalPara = new Paragraph(totalText, totalFont);
                totalPara.setAlignment(Element.ALIGN_RIGHT);
                totalPara.setSpacingBefore(10);
                totalPara.setSpacingAfter(20);
                document.add(totalPara);

        // Footer
        Paragraph footer =
                new Paragraph(
                        "Rapor Oluşturma Tarihi: "
                                + java.time.LocalDate.now()
                                        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                        SMALL_FONT);
                footer.setAlignment(Element.ALIGN_RIGHT);
                footer.setSpacingBefore(30);
                document.add(footer);

                document.close();
                return baos.toByteArray();
        }

        private com.pusula.backend.dto.MonthlySummaryDTO emptyMonthlySummary(
                        java.time.YearMonth period, String displayPeriod) {
                return com.pusula.backend.dto.MonthlySummaryDTO.builder()
                                .period(period.toString())
                                .displayPeriod(displayPeriod)
                                .totalIncome(BigDecimal.ZERO)
                                .currentAccountTransferred(BigDecimal.ZERO)
                                .cashCardCollections(BigDecimal.ZERO)
                                .currentAccountCollections(BigDecimal.ZERO)
                                .otherCashIncome(BigDecimal.ZERO)
                                .totalCollected(BigDecimal.ZERO)
                                .serviceDirectCost(BigDecimal.ZERO)
                                .otherOperatingExpenses(BigDecimal.ZERO)
                                .totalProfitExpenses(BigDecimal.ZERO)
                                .serviceCashExpenses(BigDecimal.ZERO)
                                .otherCashExpenses(BigDecimal.ZERO)
                                .totalCashExpenses(BigDecimal.ZERO)
                                .totalExpense(BigDecimal.ZERO)
                                .netProfit(BigDecimal.ZERO)
                                .netCash(BigDecimal.ZERO)
                                .carryOver(BigDecimal.ZERO)
                                .closingCumulativeProfit(BigDecimal.ZERO)
                                .openingCashBalance(BigDecimal.ZERO)
                                .closingCashBalance(BigDecimal.ZERO)
                                .build();
        }

        private PdfPTable createMonthlySummaryTable(
                        com.pusula.backend.dto.MonthlySummaryDTO summary) {
                PdfPTable table = new PdfPTable(2);
                table.setWidthPercentage(100);
                table.setSpacingBefore(10);
                table.setSpacingAfter(20);

                addFinancialSection(table, "ÖZET");
        addFinancialRow(
                table,
                "Geçmiş Dönem Birikimli Kâr / Zarar:",
                money(summary.getCarryOver()),
                financialResultColor(summary.getCarryOver()));
        addFinancialRow(table, "Satış / Ciro:", money(summary.getTotalIncome()), ACCENT_GREEN);
                if (summary.getTotalDiscounts() != null && summary.getTotalDiscounts().signum() > 0) {
            addFinancialRow(
                    table,
                    "İskonto (cirodan düşülmüş):",
                    money(summary.getTotalDiscounts()),
                    ACCENT_ORANGE);
                }
        addFinancialRow(
                table,
                "Cariye Aktarılan:",
                money(summary.getCurrentAccountTransferred()),
                ACCENT_ORANGE);
        addFinancialRow(
                table,
                "Servis Doğrudan Maliyeti:",
                money(summary.getServiceDirectCost()),
                ACCENT_RED);
        addFinancialRow(
                table,
                "Diğer Faaliyet Giderleri:",
                money(summary.getOtherOperatingExpenses()),
                ACCENT_RED);
        addFinancialRow(
                table,
                "Toplam Kârlılık Gideri:",
                money(summary.getTotalProfitExpenses()),
                ACCENT_RED);
                addFinancialRow(table, "Aylık Faaliyet Kâr / Zarar:", money(summary.getNetProfit()),
                                financialResultColor(summary.getNetProfit()));
                addFinancialRow(table, "Dönem Sonu Birikimli Kâr / Zarar:",
                                money(summary.getClosingCumulativeProfit()),
                                financialResultColor(summary.getClosingCumulativeProfit()));

                return table;
        }

        private Color financialResultColor(BigDecimal amount) {
                return amount != null && amount.signum() >= 0 ? ACCENT_GREEN : ACCENT_RED;
        }

        private String money(BigDecimal amount) {
                return String.format("%.2f ₺", amount != null ? amount : BigDecimal.ZERO);
        }

        private void addFinancialSection(PdfPTable table, String title) {
                PdfPCell cell = new PdfPCell(new Phrase(title, SECTION_FONT));
                cell.setColspan(2);
                cell.setBorder(Rectangle.NO_BORDER);
                cell.setBackgroundColor(new Color(226, 232, 240));
                cell.setPadding(7);
                table.addCell(cell);
        }

        private void addFinancialRow(PdfPTable table, String label, String value) {
                addFinancialRow(table, label, value, null);
        }

        private void addFinancialRow(PdfPTable table, String label, String value, Color valueColor) {
                PdfPCell labelCell = new PdfPCell(new Phrase(label, SECTION_FONT));
                labelCell.setBorder(Rectangle.NO_BORDER);
                labelCell.setPadding(5);

                Font valueFont = valueColor == null
                                ? NORMAL_FONT
                                : new Font(interBaseFont, NORMAL_FONT.getSize(), Font.BOLD, valueColor);
                PdfPCell valueCell = new PdfPCell(new Phrase(value, valueFont));
                valueCell.setBorder(Rectangle.NO_BORDER);
                valueCell.setPadding(5);
                valueCell.setHorizontalAlignment(Element.ALIGN_RIGHT);

                table.addCell(labelCell);
                table.addCell(valueCell);
        }

        private String getCategoryNameTurkish(String category) {
                Map<String, String> categoryNames = Map.of(
                                "RENT", "Kira",
                                "SALARY", "Maaş",
                                "BILLS", "Faturalar",
                                "FUEL", "Yakıt",
                                "FOOD", "Yemek",
                                "TAX", "Vergi",
                                "MATERIAL", "Malzeme",
                                "OTHER", "Diğer");
                return categoryNames.getOrDefault(category, category);
        }

        private String getStatusTurkish(ServiceTicket.TicketStatus status) {
                Map<String, String> statusNames = Map.of(
                                "PENDING", "Beklemede",
                                "ASSIGNED", "Atandı",
                                "IN_PROGRESS", "Devam Ediyor",
                                "COMPLETED", "Tamamlandı",
                                "CANCELLED", "İptal Edildi");
                return statusNames.getOrDefault(status.name(), status.toString());
        }
}
