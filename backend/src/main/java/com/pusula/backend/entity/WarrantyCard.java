package com.pusula.backend.entity;

import java.time.LocalDate;
import java.util.*;

public record WarrantyCard(
        String ref,
        String description,
        String kind,
        String serial,
        String provider,
        String startDate,
        String endDate,
        String location,
        boolean active) {
    static WarrantyCard make(
            String ref,
            String name,
            String kind,
            String serial,
            String provider,
            String start,
            String end,
            String site,
            LocalDate on) {
        return new WarrantyCard(
                ref,
                name,
                kind,
                serial,
                provider,
                start,
                end,
                site,
                !on.isBefore(LocalDate.parse(start)) && !on.isAfter(LocalDate.parse(end)));
    }

    public static List<WarrantyCard> forTicket(ServiceTicket t, LocalDate day) {
        List<WarrantyCard> out = new ArrayList<>();
        String site = t.getWarrantyLocation();
        if (t.getQuotePlan() != null)
            for (var l : t.getQuotePlan().view()) {
                if (l.startDate() == null) continue;
                var serials =
                        l.serials() == null || l.serials().isBlank()
                                ? new String[] {""}
                                : l.serials().split(", ");
                for (int i = 0; i < serials.length; i++)
                    out.add(
                            make(
                                    "Q-" + l.key() + "-" + i,
                                    l.description(),
                                    l.kind(),
                                    serials[i],
                                    l.provider(),
                                    l.startDate(),
                                    l.endDate(),
                                    site,
                                    day));
            }
        if (t.getWarrantyRegister() != null)
            for (var e : t.getWarrantyRegister().entries())
                out.add(
                        make(
                                "M-" + e.key(),
                                e.description(),
                                e.kind(),
                                e.serial(),
                                e.provider(),
                                e.startDate(),
                                e.endDate(),
                                site,
                                day));
        return List.copyOf(out);
    }
}
