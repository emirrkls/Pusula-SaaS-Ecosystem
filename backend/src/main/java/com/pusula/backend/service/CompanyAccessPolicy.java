package com.pusula.backend.service;

import com.pusula.backend.entity.Company;
import com.pusula.backend.entity.PlanType;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** Shared access rules for authentication, feature gates and subscriptions. */
public final class CompanyAccessPolicy {
    private CompanyAccessPolicy() {}

    public static PlanType effectivePlan(Company company) {
        return PatronTrialPolicy.active(company, java.time.Instant.now()) ? PlanType.PATRON : company.getPlanType();
    }

    public static void initializeFreePlan(Company company) {
        company.setPlanType(PlanType.CIRAK);
        company.setSubscriptionStatus("ACTIVE");
        company.setTrialEndsAt(null);
        company.setSubscriptionExpiresAt(null);
        company.setIsReadOnly(false);
    }

    public static boolean isReadOnly(Company company) {
        if (company == null) return false;
        if (company.getIsReadOnly() || "SUSPENDED".equals(company.getSubscriptionStatus())) return true;
        if (company.getPlanType() != PlanType.CIRAK
                && ("APP_STORE".equals(company.getSubscriptionProvider()) || "GOOGLE_PLAY".equals(company.getSubscriptionProvider()))
                && company.getSubscriptionExpiresAt() != null
                && !company.getSubscriptionExpiresAt().isAfter(LocalDateTime.now(java.time.ZoneOffset.UTC))) return true;
        return company.getPlanType() != PlanType.CIRAK
                && "TRIAL".equals(company.getSubscriptionStatus())
                && company.getTrialEndsAt() != null
                && !company.getTrialEndsAt().isAfter(LocalDateTime.now());
    }

    public static Integer trialDaysRemaining(Company company) {
        java.time.Instant now = java.time.Instant.now();
        if (PatronTrialPolicy.active(company, now)) {
            return PatronTrialPolicy.days(company.getPatronTrial(), now);
        }
        if (company == null || company.getPlanType() == PlanType.CIRAK
                || !"TRIAL".equals(company.getSubscriptionStatus()) || company.getTrialEndsAt() == null) return null;
        return Math.max(0, (int) ChronoUnit.DAYS.between(LocalDateTime.now(), company.getTrialEndsAt()));
    }
}
