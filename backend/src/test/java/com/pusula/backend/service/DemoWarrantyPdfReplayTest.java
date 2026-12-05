package com.pusula.backend.service;

import com.fasterxml.jackson.databind.*;
import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Explicit local read-only replay of an authorized demo API snapshot (no embedded credentials or customer data). */
class DemoWarrantyPdfReplayTest {
    @Test @EnabledIfSystemProperty(named="pusula.demo.replay",matches=".+")
    void renderActualTicketWithProductionReportService() throws Exception {
        var mapper=new ObjectMapper().findAndRegisterModules().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        var f=mapper.readTree(Files.readAllBytes(Path.of(System.getProperty("pusula.demo.replay"))));
        var t=mapper.treeToValue(f.get("t"),ServiceTicket.class);t.setCompanyId(f.at("/company/id").asLong());
        t.setWarrantyRegister(new WarrantyRegister(List.of(mapper.treeToValue(f.at("/t/recordedWarranties"),WarrantyRegister.Entry[].class))));
        var company=mapper.treeToValue(f.get("company"),Company.class);
        var customer=mapper.treeToValue(f.get("customer"),Customer.class);
        var stockUsed=new ArrayList<ServiceUsedPart>();for(var p:f.get("parts")){
            var line=new ServiceUsedPart();line.setId(p.get("id").asLong());line.setQuantityUsed(p.get("quantityUsed").decimalValue());
            line.setSellingPriceSnapshot(p.get("sellingPriceSnapshot").decimalValue());line.setUnitOfMeasure(InventoryUnit.valueOf(p.get("unitOfMeasure").asText()));
            var stock=new Inventory();stock.setId(p.get("inventoryId").asLong());
            stock.setPartName(p.get("partName").asText());line.setInventory(stock);line.setServiceTicket(t);stockUsed.add(line);
        }
        var tickets=mock(ServiceTicketRepository.class);var customers=mock(CustomerRepository.class);var companies=mock(CompanyRepository.class);
        var parts=mock(ServiceUsedPartRepository.class);
        when(tickets.findById(t.getId())).thenReturn(Optional.of(t));when(customers.findById(t.getCustomerId())).thenReturn(Optional.of(customer));
        when(companies.findById(t.getCompanyId())).thenReturn(Optional.of(company));when(parts.findByServiceTicketId(t.getId())).thenReturn(stockUsed);
        var service=new ReportService(tickets,customers,companies,mock(DailyClosingRepository.class),mock(ExpenseRepository.class),mock(UserRepository.class),
                parts,mock(ProposalRepository.class),mock(ServiceTicketNoteRepository.class),mock(FinancialTransactionRepository.class),mock(RetailSaleRepository.class));
        var bytes=service.generateServiceReport(t.getId());
        var pdf=new PdfReader(bytes);
        try {assertEquals(1,pdf.getNumberOfPages());var foot=new PdfTextExtractor(pdf).getTextFromPage(1).split("GARANTİ VE BİLGİLENDİRME")[1];
            assertTrue(foot.contains("Test AC Capacitor: 12 ay"));assertTrue(foot.contains("Demo Sıcaklık Sensörü: 6 ay (varsayılan)"));
            assertFalse(foot.contains("değişen yedek parçalar için"));assertTrue(foot.contains("işçilik için 1 (bir) yıl"));
        }finally{pdf.close();}
        Files.write(Path.of(System.getProperty("pusula.demo.pdf")),bytes);
    }
}
