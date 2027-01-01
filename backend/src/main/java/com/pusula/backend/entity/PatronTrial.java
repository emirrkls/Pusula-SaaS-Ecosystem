package com.pusula.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Embeddable
public class PatronTrial {
    @Column(name = "patron_started_at") private Instant startedAt;
    @Column(name = "patron_ends_at") private Instant endsAt;
    @Column(name = "patron_source") private String source;
    @Column(name = "patron_closed_at") private Instant closedAt;
    @Column(name = "patron_converted_at") private Instant convertedAt;
    @Column(name = "patron_converted_plan") private String convertedPlan;

    protected PatronTrial() {}
    public PatronTrial(Instant now, boolean admin) {
        startedAt = now.truncatedTo(ChronoUnit.MILLIS);
        endsAt = startedAt.plus(7, ChronoUnit.DAYS);
        source = admin ? "ADMIN" : "SELF";
    }

    public Instant startedAt() { return startedAt; }
    public Instant endsAt() { return endsAt; }
    public String source() { return source; }
    public Instant closedAt() { return closedAt; }
    public Instant convertedAt() { return convertedAt; }
    public String convertedPlan() { return convertedPlan; }

    public void extend(int days) {
        if (days < 1 || days > 30) throw new IllegalArgumentException("1–30 gün seçin.");
        endsAt = endsAt.plus(days, ChronoUnit.DAYS);
    }
    public void close(Instant now) {
        if (closedAt == null) closedAt = now;
    }

    // A first verified production subscription, not revenue or a manually assigned package.
    public void recordSubscription(Instant purchase, PlanType plan) {
        if (convertedAt != null || purchase == null || purchase.isBefore(startedAt)
                || (plan != PlanType.USTA && plan != PlanType.PATRON)) return;
        convertedAt = purchase;
        convertedPlan = plan.name();
        close(purchase);
    }
}
