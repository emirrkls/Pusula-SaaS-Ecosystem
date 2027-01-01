package com.pusula.backend.service;

import com.pusula.backend.entity.Company;
import com.pusula.backend.entity.PatronTrial;
import com.pusula.backend.entity.PlanType;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

public final class PatronTrialPolicy {
    private PatronTrialPolicy() {}

    public record View(String state, Instant startedAt, Instant endsAt, Integer daysRemaining,
                       String source, Instant closedAt, Instant convertedAt, String convertedPlan) {}

    private static boolean free(Company c) {
        return c != null && !c.isDeleted() && c.getPlanType() == PlanType.CIRAK
                && "ACTIVE".equals(c.getSubscriptionStatus()) && !c.getIsReadOnly()
                && c.getSubscriptionExpiresAt() == null && c.getTrialEndsAt() == null
                && c.getSubscriptionProvider() == null && c.getExternalSubscriptionId() == null
                && c.getIyzicoSubscriptionId() == null && c.getAppStoreTransactionHash() == null;
    }

    public static boolean active(Company c, Instant now) {
        if (!free(c)) return false;
        PatronTrial t = c.getPatronTrial();
        return t != null && t.startedAt() != null && !now.isBefore(t.startedAt()) && t.closedAt() == null
                && t.convertedAt() == null && t.endsAt() != null && now.isBefore(t.endsAt());
    }

    static int days(PatronTrial t, Instant now) {
        return (int) Duration.between(now, t.endsAt()).minusNanos(1).toDays() + 1;
    }

    public static View describe(Company c, Instant now) {
        PatronTrial t = c.getPatronTrial();
        if (t == null || t.startedAt() == null)
            return new View(free(c) ? "ELIGIBLE" : "UNAVAILABLE", null, null, null, null, null, null, null);
        boolean running = active(c, now);
        String state = t.convertedAt() != null ? "CONVERTED" : t.closedAt() != null ? "ENDED"
                : !now.isBefore(t.endsAt()) ? "EXPIRED" : running ? "ACTIVE" : "BLOCKED";
        return new View(state, t.startedAt(), t.endsAt(), running ? days(t, now) : null,
                t.source(), t.closedAt(), t.convertedAt(), t.convertedPlan());
    }

    public static void appleSubscription(Company c, String environment, LocalDateTime purchased) {
        if (c.getPatronTrial() != null && "Production".equalsIgnoreCase(environment) && purchased != null)
            c.getPatronTrial().recordSubscription(purchased.toInstant(ZoneOffset.UTC), c.getPlanType());
    }
}
