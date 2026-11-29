package com.pusula.backend.entity;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.*;

import java.math.*;
import java.time.LocalDate;
import java.util.*;

/** Immutable agreement snapshot. Null means a historical, non-itemised ticket. */
public record TicketPlan(
        List<Line> lines, BigDecimal taxRate, BigDecimal discount, String deliveredOn) {
    public TicketPlan {
        lines = List.copyOf(lines);
    }

    public record Line(
            long key,
            String kind,
            Long sourceId,
            String description,
            int planned,
            BigDecimal unitPrice,
            BigDecimal unitCost,
            int warrantyMonths,
            String provider,
            Integer used,
            String serials,
            boolean covered) {
        public Line confirm(int qty, String numbers, boolean free) {
            if (qty < 0 || qty > planned)
                throw new IllegalArgumentException("Kullanım ayrılan adedi aşamaz.");
            String serial = numbers == null ? "" : numbers.strip();
            if (serial.length() > 2000)
                throw new IllegalArgumentException("Seri numarası listesi çok uzun.");
            if (!serial.isEmpty()) {
                var values = Arrays.stream(serial.split("[,;\\n]", -1)).map(String::strip).toList();
                if (!"DEVICE".equals(kind)
                        || values.size() != qty
                        || values.stream().anyMatch(String::isBlank)
                        || new HashSet<>(
                                                values.stream()
                                                        .map(v -> v.toUpperCase(Locale.ROOT))
                                                        .toList())
                                        .size()
                                != qty)
                    throw new IllegalArgumentException(
                            "Kullanılan her cihaz için ayrı bir seri numarası girin veya alanı boş"
                                + " bırakın.");
                serial = String.join(", ", values);
            }
            return new Line(
                    key,
                    kind,
                    sourceId,
                    description,
                    planned,
                    unitPrice,
                    unitCost,
                    warrantyMonths,
                    provider,
                    qty,
                    serial,
                    free);
        }
    }

    public TicketPlan confirm(long key, int used, String serials, boolean covered) {
        if (deliveredOn != null)
            throw new IllegalStateException("Teslim edilmiş kalem değiştirilemez.");
        if (lines.stream().noneMatch(l -> l.key == key))
            throw new IllegalArgumentException("Kalem bulunamadı.");
        var updated =
                lines.stream()
                        .map(l -> l.key == key ? l.confirm(used, serials, covered) : l)
                        .toList();
        var seen = new HashSet<String>();
        for (var l : updated)
            if (l.serials != null && !l.serials.isBlank())
                for (var serial : l.serials.split(", "))
                    if (!seen.add(serial.toUpperCase(Locale.ROOT)))
                        throw new IllegalArgumentException(
                                "Aynı seri numarası iki kalemde kullanılamaz.");
        return new TicketPlan(updated, taxRate, discount, null);
    }

    public void requireConfirmed() {
        if (lines.stream().anyMatch(l -> l.used == null))
            throw new IllegalStateException(
                    "Önce teklif kalemlerinin kullanılan adetlerini onaylayın.");
    }

    public BigDecimal cost() {
        return lines.stream()
                .map(l -> l.unitCost.multiply(BigDecimal.valueOf(l.used == null ? 0 : l.used)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal gross(Line l) {
        return l.covered
                ? BigDecimal.ZERO
                : l.unitPrice
                        .multiply(BigDecimal.valueOf(l.used == null ? 0 : l.used))
                        .multiply(BigDecimal.ONE.add(taxRate.movePointLeft(2)));
    }

    // Cumulative rounding allocates fractional cents exactly once across lines.
    public BigDecimal amount(long key) {
        BigDecimal sum = BigDecimal.ZERO;
        for (var l : lines) {
            var next = sum.add(gross(l));
            if (l.key == key) return money(next).subtract(money(sum));
            sum = next;
        }
        throw new IllegalArgumentException("Kalem bulunamadı.");
    }

    public BigDecimal total(boolean labor) {
        BigDecimal sum = BigDecimal.ZERO, result = BigDecimal.ZERO;
        for (var l : lines) {
            var next = sum.add(gross(l));
            if (labor == "LABOR".equals(l.kind))
                result = result.add(money(next).subtract(money(sum)));
            sum = next;
        }
        return result;
    }

    public BigDecimal effectiveDiscount() {
        return discount.min(total(true).add(total(false)));
    }

    static BigDecimal money(BigDecimal n) {
        return n.setScale(2, RoundingMode.HALF_UP);
    }

    public TicketPlan delivered(LocalDate date) {
        requireConfirmed();
        return deliveredOn == null
                ? new TicketPlan(lines, taxRate, discount, date.toString())
                : this;
    }

    public record View(
            long key,
            String kind,
            String description,
            int planned,
            Integer used,
            String serials,
            boolean covered,
            int warrantyMonths,
            String provider,
            String startDate,
            String endDate,
            BigDecimal amount) {}

    public List<View> view() {
        var result = new ArrayList<View>();
        BigDecimal sum = BigDecimal.ZERO;
        for (var l : lines) {
            var next = sum.add(gross(l));
            boolean active =
                    deliveredOn != null && l.used != null && l.used > 0 && l.warrantyMonths > 0;
            result.add(
                    new View(
                            l.key,
                            l.kind,
                            l.description,
                            l.planned,
                            l.used,
                            l.serials,
                            l.covered,
                            l.warrantyMonths,
                            l.provider,
                            active ? deliveredOn : null,
                            active
                                    ? LocalDate.parse(deliveredOn)
                                            .plusMonths(l.warrantyMonths)
                                            .toString()
                                    : null,
                            money(next).subtract(money(sum))));
            sum = next;
        }
        return List.copyOf(result);
    }

    @Converter
    public static class Codec implements AttributeConverter<TicketPlan, String> {
        private static final ObjectMapper JSON = new ObjectMapper();

        public String convertToDatabaseColumn(TicketPlan value) {
            try {
                return value == null ? null : JSON.writeValueAsString(value);
            } catch (Exception e) {
                throw new IllegalStateException("Fiş kalemleri yazılamadı", e);
            }
        }

        public TicketPlan convertToEntityAttribute(String value) {
            try {
                return value == null ? null : JSON.readValue(value, TicketPlan.class);
            } catch (Exception e) {
                throw new IllegalStateException("Fiş kalemleri okunamadı", e);
            }
        }
    }
}
