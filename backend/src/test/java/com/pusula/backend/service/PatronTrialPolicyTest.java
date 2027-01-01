package com.pusula.backend.service;

import com.pusula.backend.entity.*;
import java.time.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PatronTrialPolicyTest {
    private final Instant start = Instant.parse("2026-12-29T23:03:04.222Z");
    private final Company c = new Company();

    private PatronTrial trial() {
        CompanyAccessPolicy.initializeFreePlan(c);
        c.setPatronTrial(new PatronTrial(start,false));
        return c.getPatronTrial();
    }

    @Test void exactSevenDaysNoEarlyZeroOrReadOnly() {
        var t = trial();
        Instant end = start.plus(Duration.ofHours(168));
        assertEquals(end,t.endsAt());
        assertFalse(PatronTrialPolicy.active(c,start.minusNanos(1)));
        assertEquals(7,PatronTrialPolicy.describe(c,start).daysRemaining());
        assertEquals(4,PatronTrialPolicy.describe(c,end.minus(Duration.ofDays(3)).minusNanos(1)).daysRemaining());
        assertEquals(3,PatronTrialPolicy.describe(c,end.minus(Duration.ofDays(3))).daysRemaining());
        assertEquals(1,PatronTrialPolicy.describe(c,end.minusNanos(1)).daysRemaining());
        assertEquals("EXPIRED",PatronTrialPolicy.describe(c,end).state());
        assertFalse(CompanyAccessPolicy.isReadOnly(c));
        assertEquals(PlanType.CIRAK,c.getPlanType());
        assertNull(c.getSubscriptionExpiresAt());
    }

    @Test void entitlementAndSuspension() {
        CompanyAccessPolicy.initializeFreePlan(c);
        var now = Instant.now();
        c.setPatronTrial(new PatronTrial(now,false));
        assertEquals(PlanType.PATRON,CompanyAccessPolicy.effectivePlan(c));
        assertEquals(7,CompanyAccessPolicy.trialDaysRemaining(c));
        c.setSubscriptionStatus("SUSPENDED");
        assertEquals(PlanType.CIRAK,CompanyAccessPolicy.effectivePlan(c));
        assertTrue(CompanyAccessPolicy.isReadOnly(c));
        c.setSubscriptionStatus("ACTIVE");
        c.setIsReadOnly(true);
        assertFalse(PatronTrialPolicy.active(c,now));
        c.setIsReadOnly(false);
        c.setSubscriptionProvider("APP_STORE");
        assertFalse(PatronTrialPolicy.active(c,now));
        c.setPlanType(PlanType.USTA);
        assertEquals(PlanType.USTA,CompanyAccessPolicy.effectivePlan(c));
        c.setSubscriptionProvider(null);
        c.getPatronTrial().recordSubscription(now,PlanType.USTA);
        CompanyAccessPolicy.initializeFreePlan(c);
        assertEquals("CONVERTED",PatronTrialPolicy.describe(c,now).state());
        assertEquals(PlanType.CIRAK,CompanyAccessPolicy.effectivePlan(c));
    }

    @Test void conversionIsFirstVerifiedSubscriptionNotTestOrOldRestore() {
        var t = trial();
        c.setPlanType(PlanType.PATRON);
        var bought = LocalDateTime.ofInstant(start.plusSeconds(10), ZoneOffset.UTC);
        PatronTrialPolicy.appleSubscription(c,"Sandbox",bought);
        PatronTrialPolicy.appleSubscription(c,"Production",bought.minusDays(1));
        assertNull(t.convertedAt());
        PatronTrialPolicy.appleSubscription(c,"Production",bought);
        t.recordSubscription(start.plusSeconds(30),PlanType.USTA);
        assertEquals(start.plusSeconds(10),t.convertedAt());
        assertEquals("PATRON",t.convertedPlan());
        assertNull(GooglePlayVerificationServiceImpl.productionStart(Map.of("testPurchase", Map.of(),"startTime",start.toString())));
        assertNull(GooglePlayVerificationServiceImpl.productionStart(Map.of("startTime","bad")));
        assertEquals(start, GooglePlayVerificationServiceImpl.productionStart(Map.of("startTime",start.toString())));
    }
}
