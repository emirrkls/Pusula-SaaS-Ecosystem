package com.pusula.desktop.util;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.pusula.desktop.util.CustomerHistoryPdf.Row;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CustomerHistoryPdfTest {
    @TempDir Path directory;

    @Test
    void exportsTurkishTextAndSuppliedOrderWithDateRangeAndCount() throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 31);
        Path file = directory.resolve("geçmiş.pdf");
        var rows = List.of(
                new Row(day, 2112L, "İç ünite soğutmuyor", "Salon kliması", "Tamamlandı", "Şule Yıldız"),
                new Row(day.minusDays(1), 2109L, "Filtre değişimi", "Ofis kliması", "Atandı", "Uğur Çelik"));
        CustomerHistoryPdf.write(file, "Güneş Apartmanı", day.minusDays(7), day, rows);
        try (PdfReader pdf = new PdfReader(file.toString())) {
            assertEquals(1, pdf.getNumberOfPages());
            String text = new PdfTextExtractor(pdf).getTextFromPage(1);
            for (String token : List.of("Güneş Apartmanı", "24.12.2026", "31.12.2026", "2 kayıt",
                    "#2112", "#2109", "İç ünite soğutmuyor", "Salon kliması", "Tamamlandı", "Şule Yıldız")) {
                assertTrue(text.contains(token), () -> token + " not found in " + text);
            }
            assertTrue(text.indexOf("#2112") < text.indexOf("#2109"));
        }
        if (Boolean.getBoolean("writeReportSamples")) {
            Path samples = Files.createDirectories(Path.of("target", "report-samples"));
            Files.copy(file, samples.resolve("customer-history-sample.pdf"), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    @Test
    void repeatsColumnHeadersAndPreservesLongRowsAcrossPages() throws Exception {
        Path file = directory.resolve("multi.pdf");
        var rows = new ArrayList<Row>();
        rows.add(new Row(null, 102L, "Filtre temizliği ve kontrol. ".repeat(160) + "BitişKaydı", null, null, null));
        for (long id = 103; id <= 139; id++) {
            rows.add(new Row(null, id, "Bakım", null, "Atandı", "Ece"));
        }
        CustomerHistoryPdf.write(file, "Örnek", null, null, rows);
        try (PdfReader pdf = new PdfReader(file.toString())) {
            assertTrue(pdf.getNumberOfPages() > 1);
            var extractor = new PdfTextExtractor(pdf);
            StringBuilder report = new StringBuilder();
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                String text = extractor.getTextFromPage(page);
                assertTrue(text.contains("Teknisyen"));
                report.append(text);
            }
            assertTrue(report.toString().contains("BitişKaydı"));
            assertTrue(report.toString().contains("#139"));
        }
    }

    @Test
    void failedExportsLeaveExistingContentIntactAndNoTemporaryFiles() throws IOException {
        Path file = Files.writeString(directory.resolve("existing.pdf"), "original");
        assertThrows(IllegalArgumentException.class,
                () -> CustomerHistoryPdf.write(file, "Test", null, null, List.of()));
        assertEquals("original", Files.readString(file));
        var rows = List.of(new Row(null, 501L, "Bakım", null, null, null));
        Path occupied = Files.createDirectory(directory.resolve("occupied.pdf"));
        Files.writeString(occupied.resolve("marker"), "original");
        assertThrows(IOException.class, () -> CustomerHistoryPdf.write(occupied, "Test", null, null, rows));
        assertEquals("original", Files.readString(occupied.resolve("marker")));
        try (var entries = Files.list(directory)) {
            assertEquals(2, entries.count());
        }
    }
}
