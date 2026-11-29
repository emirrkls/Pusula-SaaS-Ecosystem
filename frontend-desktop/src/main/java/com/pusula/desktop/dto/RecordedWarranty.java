package com.pusula.desktop.dto;

public record RecordedWarranty(
        String key,
        String kind,
        String description,
        String serial,
        String provider,
        int months,
        String startDate,
        String endDate) {}
