package com.pusula.desktop.util;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class CustomerHistoryPdf {
    // Only fields shown in the history table are eligible for the customer copy.
    public record Row(LocalDate date, Long id, String description, String device, String status, String technician) {}

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu");
    private static final Color NAVY = new Color(0x142B4E);
    private static final Color ACCENT = new Color(0x008CA8);
    private static final Color MUTED = new Color(0x50627B);
    private static final Color STRIPE = new Color(0xF5F8FA);
    private static final Color RULE = new Color(0xDCE5ED);

    private CustomerHistoryPdf() {}

    public static void write(Path destination, String customerName, LocalDate start, LocalDate end,
                             List<Row> rows) throws IOException {
        if (rows.isEmpty()) throw new IllegalArgumentException("Aktarılacak servis kaydı yok.");
        if (start != null && end != null && start.isAfter(end)) {
            throw new IllegalArgumentException("Başlangıç tarihi bitiş tarihinden sonra olamaz.");
        }
        Path target = destination.toAbsolutePath();
        Path temporary = Files.createTempFile(target.getParent(), ".servis-gecmisi-", ".pdf");
        try {
            try (OutputStream out = Files.newOutputStream(temporary)) {
                render(out, customerName, start, end, rows);
            } catch (DocumentException error) {
                throw new IOException("Servis geçmişi PDF dosyasına yazılamadı.", error);
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void render(OutputStream out, String customerName, LocalDate start, LocalDate end,
                               List<Row> rows) throws IOException {
        BaseFont face;
        try (InputStream font = CustomerHistoryPdf.class.getResourceAsStream("/fonts/Inter.ttf")) {
            if (font == null) throw new IOException("Rapor yazı tipi yüklenemedi.");
            face = BaseFont.createFont("Inter.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true,
                    font.readAllBytes(), null);
        }
        Font caption = new Font(face, 9, Font.NORMAL, MUTED);
        Font heading = new Font(face, 9, Font.BOLD, Color.WHITE);
        Font body = new Font(face, 9.5f, Font.NORMAL, NAVY);
        try (Document document = new Document(PageSize.A4.rotate(), 38, 38, 32, 48)) {
            PdfWriter writer = PdfWriter.getInstance(document, out);
            writer.setPageEvent(new PdfPageEventHelper() {
                @Override
                public void onEndPage(PdfWriter pdf, Document page) {
                    ColumnText.showTextAligned(pdf.getDirectContent(), Element.ALIGN_LEFT,
                            new Phrase("Pusula Servis Yönetimi", caption), page.left(), 22, 0);
                    ColumnText.showTextAligned(pdf.getDirectContent(), Element.ALIGN_RIGHT,
                            new Phrase("Sayfa " + pdf.getPageNumber(), caption), page.right(), 22, 0);
                }
            });
            document.open();
            document.add(new Paragraph("Servis geçmişi", new Font(face, 22, Font.BOLD, NAVY)));
            document.add(new Paragraph(text(customerName), new Font(face, 13, Font.BOLD, NAVY)));
            Paragraph details = new Paragraph(range(start, end) + "     •     " + rows.size()
                    + " kayıt     •     Rapor tarihi " + DATE.format(LocalDate.now()), caption);
            details.setSpacingBefore(4);
            details.setSpacingAfter(16);
            document.add(details);

            PdfPTable table = new PdfPTable(new float[]{79, 71, 135, 249, 106, 126});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            table.setSplitRows(true);
            table.setSplitLate(false);
            for (String label : List.of("Tarih", "Fiş no", "Cihaz", "Sorun", "Durum", "Teknisyen")) {
                PdfPCell header = cell(label, heading, NAVY);
                header.setBorderColor(ACCENT);
                header.setBorderWidth(1.5f);
                table.addCell(header);
            }
            int index = 0;
            for (Row row : rows) {
                Color background = index++ % 2 == 0 ? Color.WHITE : STRIPE;
                table.addCell(cell(row.date() == null ? null : DATE.format(row.date()), body, background));
                table.addCell(cell(row.id() == null ? null : "#" + row.id(), body, background));
                table.addCell(cell(row.device(), body, background));
                table.addCell(cell(row.description(), body, background));
                table.addCell(cell(row.status(), body, background));
                table.addCell(cell(row.technician(), body, background));
            }
            document.add(table);
        }
    }

    private static PdfPCell cell(String content, Font font, Color background) {
        PdfPCell cell = new PdfPCell(new Phrase(text(content), font));
        cell.setPadding(8);
        cell.setLeading(0, 1.3f);
        cell.setBackgroundColor(background);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderWidth(0.4f);
        cell.setBorderColor(RULE);
        return cell;
    }

    private static String range(LocalDate start, LocalDate end) {
        if (start == null) return end == null ? "Tüm tarihler" : "Bitiş " + DATE.format(end);
        return end == null ? "Başlangıç " + DATE.format(start) : DATE.format(start) + " – " + DATE.format(end);
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? "—" : value.strip();
    }
}
