package com.pusula.desktop.dto;

import java.util.Map;

public record AccessContext(String planType, Map<String, Boolean> features, Boolean isReadOnly,
                            Integer trialDaysRemaining, Trial patronTrial) {
    public record Trial(String state, String endsAt) {}

    public boolean eligible() {
        return "CIRAK".equals(planType) && Boolean.FALSE.equals(isReadOnly)
                && patronTrial != null && "ELIGIBLE".equals(patronTrial.state());
    }

    public boolean active() {
        return "PATRON".equals(planType) && patronTrial != null && "ACTIVE".equals(patronTrial.state())
                && trialDaysRemaining != null && trialDaysRemaining > 0;
    }

    public String buttonText() {
        if (eligible()) return "Patron’u 7 gün dene";
        if (active()) return "Deneme · " + trialDaysRemaining + " gün kaldı";
        return "Paket bilgisi";
    }
}
