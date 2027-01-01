package com.pusula.desktop.controller;

import com.pusula.desktop.dto.ServiceTicketDTO;

import java.time.LocalDate;
import java.util.Objects;

/** The date range follows the date printed on the customer card, including both endpoints. */
final class CustomerHistoryFilter {
    private final String[] terms;
    private final LocalDate start;
    private final LocalDate end;

    CustomerHistoryFilter(String query, LocalDate start, LocalDate end) {
        String text = SearchText.normalize(query);
        this.terms = text.isEmpty() ? new String[0] : text.split(" ");
        this.start = start;
        this.end = end;
    }

    static LocalDate dateOf(ServiceTicketDTO ticket) {
        var date = ticket.getScheduledDate() != null ? ticket.getScheduledDate() : ticket.getCreatedAt();
        return date == null ? null : date.toLocalDate();
    }

    boolean validRange() {
        return start == null || end == null || !start.isAfter(end);
    }

    boolean active() {
        return terms.length > 0 || start != null || end != null;
    }

    boolean matches(ServiceTicketDTO ticket, String technician, String status) {
        if (start != null || end != null) {
            LocalDate date = dateOf(ticket);
            if (date == null || (start != null && date.isBefore(start)) || (end != null && date.isAfter(end))) {
                return false;
            }
        }
        if (terms.length == 0) return true;

        String text = SearchText.normalize(String.join(" ",
                ticket.getId() == null ? "" : "#" + ticket.getId(),
                Objects.toString(ticket.getDescription(), ""),
                Objects.toString(technician, ""), Objects.toString(status, "")));
        for (String term : terms) {
            if (!text.contains(term)) return false;
        }
        return true;
    }
}
