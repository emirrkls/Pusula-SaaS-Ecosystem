package com.pusula.desktop.controller;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import com.pusula.desktop.dto.*;

import org.junit.jupiter.api.Test;

class QuoteWireTest {
    final Gson gson =
            new com.google.gson.GsonBuilder()
                    .registerTypeAdapter(
                            java.time.LocalDateTime.class,
                            new com.pusula.desktop.util.LocalDateTimeTypeAdapter())
                    .registerTypeAdapter(
                            java.time.LocalDate.class,
                            new com.pusula.desktop.util.LocalDateTypeAdapter())
                    .create();

    @Test
    void financeAndWarrantyAmountsSurviveTheWireWhileLegacyDoesNotInventRows() {
        assertTrue(gson.fromJson("{\"id\":1}", ServiceTicketDTO.class).getQuoteLines().isEmpty());
        var ticket =
                gson.fromJson(
                        """
{"id":2,"quotePartsTotal":120.25,"quoteLines":[{"key":6,"kind":"DEVICE","description":"Pompa","planned":2,"used":1,"serials":"P-1","warrantyMonths":24,"provider":"MANUFACTURER","startDate":"2024-02-29","endDate":"2026-02-28","amount":120.25}]}
""",
                        ServiceTicketDTO.class);
        assertEquals("120.25", ticket.getQuotePartsTotal().toPlainString());
        assertTrue(ticket.getQuoteLines().get(0).warranty().contains("P-1"));
        assertTrue(ticket.getQuoteLines().get(0).warranty().contains("Üretici"));
    }

    @Test
    void foreignDeviceAndQuoteKeepSeparateCurrenciesAndRoundPerUnit() {
        var device = new CommercialDeviceDTO();
        device.setBuyingFx(FxPrice.parse("USD", "600.25", "39,123456"));
        device.setSellingFx(FxPrice.parse("EUR", "870,50", "42.125"));
        var response = gson.fromJson(gson.toJson(device), CommercialDeviceDTO.class);
        assertEquals("USD", response.getBuyingFx().currency());
        var line = new ProposalItemDTO();
        line.setUnitFx(response.getSellingFx());
        line.setUnitPrice(line.getUnitFx().toTry());
        var saved = gson.fromJson(gson.toJson(line), ProposalItemDTO.class);
        assertEquals("1.741,00 EUR", saved.getUnitFx().display(2));
        assertEquals("36669.81", saved.getUnitPrice().toPlainString());
        assertEquals("42,125", saved.getUnitFx().rateText());
        assertEquals("1.01", FxPrice.parse("GBP","1","1,005").toTry().toPlainString());
        assertEquals("42.00", FxPrice.parse("TRY","42","").toTry().toPlainString());
        for (String bad : new String[]{"", "-1", "0", "0.1234567", "1,2,3", "1e3"})
            assertThrows(IllegalArgumentException.class, () -> FxPrice.parse("USD","1",bad));
        assertNull(gson.fromJson("{\"unitPrice\":120}", ProposalItemDTO.class).getUnitFx());
    }

    @Test
    void deviceCatalogIdentityDoesNotTurnIntoAPartOrTextOnEdit() {
        var line =
                gson.fromJson(
                        """
{"lineKind":"DEVICE","deviceId":4,"warrantyMonths":24,"warrantyProvider":"SERVICE"}
""",
                        ProposalItemDTO.class);
        line.setQuantity(2);
        var saved = gson.fromJson(gson.toJson(line), ProposalItemDTO.class);
        assertNull(saved.getInventoryId());
        assertEquals(4L, saved.getDeviceId());
        assertEquals(24, saved.getWarrantyMonths());
    }
}
