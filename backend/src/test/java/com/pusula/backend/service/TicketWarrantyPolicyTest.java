package com.pusula.backend.service;

import static org.junit.jupiter.api.Assertions.*;

import com.pusula.backend.entity.*;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

class TicketWarrantyPolicyTest {
    TicketPlan.Line line(int id, String kind, String price, int months) {
        return new TicketPlan.Line(
                id,
                kind,
                (long) id,
                "Test " + id,
                2,
                new BigDecimal(price),
                BigDecimal.ONE,
                months,
                "SERVICE",
                null,
                "",
                false);
    }

    final TicketPlan plan =
            new TicketPlan(
                    List.of(
                            line(1, "DEVICE", "1.01", 12),
                            line(2, "PART", "2.01", 6),
                            line(3, "LABOR", "3.01", 0)),
                    new BigDecimal("17"),
                    BigDecimal.ONE,
                    null);

    @Test
    void excessNegativeMissingAndRepeatedSerialsAreRejected() {
        for (int n : List.of(-1, 3))
            assertThrows(IllegalArgumentException.class, () -> plan.confirm(1, n, "", false));
        for (String s : List.of("same,SAME", "A,", "A", "A,B,C"))
            assertThrows(IllegalArgumentException.class, () -> plan.confirm(1, 2, s, false));
        assertThrows(IllegalArgumentException.class, () -> plan.confirm(77, 1, "", false));
        assertThrows(IllegalArgumentException.class, () -> plan.confirm(2, 1, "A", false));
        assertThrows(IllegalStateException.class, () -> plan.delivered(LocalDate.now()));
    }

    @Test
    void prorationRoundingChargeAndWarrantyUseActualUnits() {
        var all = plan.confirm(1, 1, "a", false).confirm(2, 1, "", false).confirm(3, 1, "", false);
        assertEquals(0, new BigDecimal("7.06").compareTo(all.total(true).add(all.total(false))));
        var p =
                all.confirm(2, 0, "", false)
                        .confirm(3, 1, "", true)
                        .delivered(LocalDate.of(2024, 2, 29));
        assertEquals("2025-02-28", p.view().get(0).endDate());
        assertNull(p.view().get(1).endDate());
        assertEquals(0, p.total(true).signum());
        assertEquals(0, BigDecimal.valueOf(2).compareTo(p.cost()));
        assertSame(p, p.delivered(LocalDate.of(2027, 1, 1)));
        assertThrows(IllegalStateException.class, () -> p.confirm(1, 2, "A,B", false));
    }

    @Test
    void guaranteesRetainHistoryAndIdempotentKeys() {
        var r = new WarrantyRegister(List.of());
        var key = UUID.randomUUID();
        var d = LocalDate.of(2024, 1, 31);
        var saved = r.record(key, "PART", "Pompa", "X", "SERVICE", 1, d);
        assertEquals("2024-02-29", saved.entries().get(0).endDate());
        assertSame(saved, saved.record(key, "PART", "Pompa", "X", "SERVICE", 1, d));
        assertThrows(
                IllegalStateException.class,
                () -> saved.record(key, "DEVICE", "Yeni", "B", "SERVICE", 2, d));
        assertThrows(
                IllegalArgumentException.class,
                () -> saved.record(UUID.randomUUID(), "PART", "Başka", "x", "SERVICE", 1, d));
        for (int n : List.of(-1, 0, 601))
            assertThrows(
                    IllegalArgumentException.class,
                    () -> r.record(key, "PART", "P", "", "SERVICE", n, d));
        assertThrows(
                IllegalArgumentException.class,
                () -> r.record(key, "PART", "P", "", "UNKNOWN", 6, d));
        var codec = new WarrantyRegister.Codec();
        assertEquals(saved, codec.convertToEntityAttribute(codec.convertToDatabaseColumn(saved)));
    }

    @Test
    void zeroPriceDoesNotEraseCostOrCreateDiscountCredit() {
        var p = plan.confirm(1, 1, "", true).confirm(2, 0, "", false).confirm(3, 0, "", false);
        assertEquals(0, p.effectiveDiscount().signum());
        assertEquals(0, BigDecimal.ONE.compareTo(p.cost()));
        var codec = new TicketPlan.Codec();
        assertEquals(p, codec.convertToEntityAttribute(codec.convertToDatabaseColumn(p)));
    }
}
