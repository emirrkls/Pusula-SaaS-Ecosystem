package com.pusula.desktop.controller;

import com.pusula.desktop.dto.ServiceTicketDTO;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class CustomerHistoryFilterTest {
    private final LocalDate date = LocalDate.of(2026, 12, 31);

    @Test
    void matchesAllWordsAcrossVisibleFieldsWithoutSearchingPrivateNotes() {
        var ticket = new ServiceTicketDTO();
        ticket.setId(2093L);
        ticket.setDescription("İç ünite soğutmuyor");
        ticket.setTechnicianPrivateNote("Gizli bilgi");
        var filter = new CustomerHistoryFilter("  yildiz   SOĞUTMUYOR  #2093  ic  tamamlandi ", null, null);
        assertTrue(filter.matches(ticket, "Ömer Yıldız", "Tamamlandı"));
        assertFalse(filter.matches(ticket, "Ömer Yıldız", "Atandı"));
        assertFalse(new CustomerHistoryFilter("gizli", null, null).matches(ticket, null, null));
        assertTrue(new CustomerHistoryFilter("2093", null, null).matches(ticket, null, null));
    }

    @Test
    void usesScheduledDayThenCreationDayAndIncludesEachEndpoint() {
        var ticket = new ServiceTicketDTO();
        ticket.setCreatedAt(date.atTime(23, 59, 59));
        ticket.setCompletedAt(date.plusDays(3).atStartOfDay());
        var singleDay = new CustomerHistoryFilter(null, date, date);
        assertTrue(singleDay.matches(ticket, null, null));
        ticket.setScheduledDate(date.plusDays(1).atStartOfDay());
        assertFalse(singleDay.matches(ticket, null, null));
        assertTrue(new CustomerHistoryFilter("", date.plusDays(1), null).matches(ticket, null, null));
        assertTrue(new CustomerHistoryFilter("", null, date.plusDays(1)).matches(ticket, null, null));
        assertFalse(new CustomerHistoryFilter("", null, date).matches(ticket, null, null));
        assertFalse(new CustomerHistoryFilter("", date.plusDays(2), null).matches(ticket, null, null));
    }

    @Test
    void undatedRowsNeedNoDateConstraintAndReversedRangesAreInvalid() {
        var ticket = new ServiceTicketDTO();
        var empty = new CustomerHistoryFilter("   ", null, null);
        assertFalse(empty.active());
        assertTrue(empty.matches(ticket, null, null));
        assertFalse(new CustomerHistoryFilter("", date, null).matches(ticket, null, null));
        var reversed = new CustomerHistoryFilter(null, date.plusDays(1), date);
        ticket.setCreatedAt(date.atStartOfDay());
        assertFalse(reversed.validRange());
        assertFalse(reversed.matches(ticket, null, null));
    }
}
