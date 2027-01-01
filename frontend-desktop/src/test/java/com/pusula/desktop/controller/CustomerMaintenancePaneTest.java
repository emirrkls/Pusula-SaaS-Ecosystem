package com.pusula.desktop.controller;

import com.google.gson.Gson;
import com.pusula.desktop.api.MaintenanceApi.Unit;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CustomerMaintenancePaneTest {
    private static final LocalDateTime NOW = LocalDateTime.parse("2027-01-10T12:00");

    private Unit unit(String status, Long appointment) {
        return new Unit(3L, 6, 4L, null, null, "Salon", "2027-01-12", 15L, appointment, status);
    }

    @Test
    void remindersUseOfficeCycleAndExcludeBookedUnits() {
        Unit upcoming = new Gson().fromJson("""
                {"id":3,"customerId":4,"label":"Salon","dueDate":"2027-01-12",
                 "notifyOn":"2027-01-05","status":"UPCOMING","revision":6}
                """, Unit.class);
        assertEquals("2027-01-05", upcoming.notifyOn());
        var booked = unit("UPCOMING", 44L);
        assertEquals(2, CustomerMaintenancePane.reminderCount(List.of(
                upcoming, unit("OVERDUE", null), booked, unit("PLANNED", null),
                unit("BOOKED", null), unit("NONE", null))));
        assertEquals("Randevu #44", CustomerMaintenancePane.statusLabel(booked));
        assertEquals("Aranacak", CustomerMaintenancePane.statusLabel(upcoming));
        assertNull(CustomerMaintenancePane.parse("2027-02-29"));
    }

    @Test
    void postponementPreservesRevisionAndNeverCreatesAnAppointment() {
        var row = unit("UPCOMING", null);
        assertNull(CustomerMaintenanceDialogs.changeFor(row, false, NOW.plusDays(2), NOW));
        var change = CustomerMaintenanceDialogs.changeFor(row, false, NOW.plusDays(3), NOW);
        assertEquals(6L, change.revision());
        assertEquals(15L, change.sourceTicketId());
        assertEquals("2027-01-13", change.date());
        assertNull(change.appointment());
    }

    @Test
    void bookingRequiresFutureTimeAndCannotRepeatForSameCycle() {
        var row = unit("UPCOMING", null);
        assertNull(CustomerMaintenanceDialogs.changeFor(row, true, NOW, NOW));
        assertNull(CustomerMaintenanceDialogs.changeFor(unit("BOOKED", 44L), true, NOW.plusHours(1), NOW));
        var change = CustomerMaintenanceDialogs.changeFor(row, true, NOW.plusHours(1), NOW);
        assertEquals("2027-01-10T13:00", change.appointment());
        assertNull(change.date());
    }
}
