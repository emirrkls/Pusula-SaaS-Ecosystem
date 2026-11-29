package com.pusula.desktop.dto;

import java.math.BigDecimal;

public record QuoteLine(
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
        BigDecimal amount) {
    public String warranty() {
        return description
                + " · "
                + ("MANUFACTURER".equals(provider) ? "Üretici" : "Servis")
                + " · "
                + startDate
                + " → "
                + endDate
                + (serials == null || serials.isBlank() ? "" : " · Seri: " + serials);
    }
}
