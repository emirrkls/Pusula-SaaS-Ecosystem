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
