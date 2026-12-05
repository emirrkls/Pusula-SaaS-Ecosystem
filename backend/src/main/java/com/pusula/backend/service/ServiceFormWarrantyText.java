package com.pusula.backend.service;

import com.pusula.backend.entity.RetailSale;
import com.pusula.backend.entity.ServiceTicket;
import com.pusula.backend.entity.ServiceUsedPart;
import java.util.*;

/** A description of the saved agreement for a PDF, never a new entitlement. */
record ServiceFormWarrantyText(List<String> entries, String fallback) {
    static ServiceFormWarrantyText from(ServiceTicket ticket, List<ServiceUsedPart> parts, List<RetailSale> sales) {
        var terms = new ArrayList<>(WarrantyTerms.ticket(ticket,parts));
        for (var sale:sales) terms.addAll(WarrantyTerms.sale(sale,true,WarrantyTerms.delivered(ticket)));
        var rows = terms.stream().filter(t -> !(t.defaultTerm() && "LABOR".equals(t.kind())))
                .map(t -> t.defaultTerm() ? "Parça · "+t.label()+": 6 ay (varsayılan)"
                        : row(t.kind(),t.label(),t.months(),t.provider(),Objects.toString(t.start(),null),
                                Objects.toString(t.end(),null),t.serial())).toList();
        boolean otherLabor = WarrantyTerms.defaultLabor(ticket) || terms.stream().anyMatch(t->t.defaultTerm() && "LABOR".equals(t.kind()));
        String fallback = rows.isEmpty() ? "Ayrıca süre belirtilmediğinde değişen yedek parça 6 (altı) ay, işçilik 1 (bir) yıl garantilidir."
                : otherLabor ? "Ayrıca süre belirtilmeyen kalemlerde garanti süresi: işçilik için 1 (bir) yıl." : "";
        return new ServiceFormWarrantyText(rows, fallback);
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
