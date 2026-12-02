package com.pusula.backend.service;

import com.pusula.backend.entity.RetailSale;
import com.pusula.backend.entity.ServiceTicket;
import com.pusula.backend.entity.ServiceUsedPart;
import java.util.*;

/** A description of the saved agreement for a PDF, never a new entitlement. */
record ServiceFormWarrantyText(List<String> entries, String fallback) {
    static ServiceFormWarrantyText from(ServiceTicket ticket, List<ServiceUsedPart> parts, List<RetailSale> sales) {
        List<String> rows = new ArrayList<>();
        Set<Long> registeredParts = new HashSet<>();
        boolean manualLabor = false;
        if (ticket.getWarrantyRegister() != null) {
            for (var e : ticket.getWarrantyRegister().entries()) {
                rows.add(row(e.kind(), e.description(), e.months(), e.provider(), e.startDate(), e.endDate(), e.serial()));
                if (e.usedPartId() != null) registeredParts.add(e.usedPartId());
                if ("LABOR".equals(e.kind())) manualLabor = true;
            }
        }
        boolean otherParts = parts.stream().anyMatch(p -> !registeredParts.contains(p.getId()));
        var plan = ticket.getQuotePlan();
        boolean otherLabor = !manualLabor && (plan == null || (ticket.getLaborFee() != null
                && ticket.getLaborFee().compareTo(plan.total(true)) > 0));
        if (ticket.getQuotePlan() != null) {
            for (var line : ticket.getQuotePlan().view()) {
                if (line.used() == null || line.used() <= 0) continue;
                if (line.warrantyMonths() > 0) {
                    rows.add(row(line.kind(), line.description(), line.warrantyMonths(), line.provider(),
                            line.startDate(), line.endDate(), line.serials()));
                } else if ("PART".equals(line.kind())) otherParts = true;
                else if ("LABOR".equals(line.kind())) otherLabor = true;
            }
        }
        // A sale's warranty starts at sale, not at installation. Never look up by customer alone.
        for (var sale : sales) {
            for (var item : sale.getLines()) {
                if (item.getMonths() != null && item.getMonths() > 0 && item.getWarrantyEnd() != null) {
                    rows.add(row(item.getKind(), item.getLabel(), item.getMonths(), item.getProvider(),
                            sale.getSaleDate().toString(), item.getWarrantyEnd().toString(), item.getSerial()));
                } else if ("PART".equals(item.getKind())) otherParts = true;
            }
        }
        String fallback;
        if (rows.isEmpty()) {
            fallback = "Ayrıca süre belirtilmediğinde değişen yedek parça 6 (altı) ay, işçilik 1 (bir) yıl garantilidir.";
        } else {
            // Manual labor descriptions have no line IDs. Do not infer coverage from matching names.
            List<String> defaults = new ArrayList<>();
            if (otherParts) defaults.add("değişen yedek parçalar için 6 (altı) ay");
            if (otherLabor) defaults.add("işçilik için 1 (bir) yıl");
            fallback = defaults.isEmpty() ? "" : "Ayrıca süre belirtilmeyen kalemlerde garanti süresi: "
                    + String.join(", ", defaults) + ".";
        }
        return new ServiceFormWarrantyText(List.copyOf(rows), fallback);
    }

    private static String row(String kind, String label, int months, String provider,
                              String start, String end, String serial) {
        String type = switch (kind) { case "DEVICE" -> "Cihaz"; case "PART" -> "Parça"; case "LABOR" -> "İşçilik";
            default -> throw new IllegalArgumentException("Bilinmeyen garanti türü"); };
        return type + " · " + label + ": " + months + " ay · "
                + ("MANUFACTURER".equals(provider) ? "Üretici" : "Servis") + " · "
                + (end == null ? "Teslimde başlar" : start + " / " + end)
                + (serial == null || serial.isBlank() ? "" : " · Seri: " + serial);
    }
}
