package com.pusula.desktop.dto;

public record WarrantyCard(
        String ref,
        String description,
        String kind,
        String serial,
        String provider,
        String startDate,
        String endDate,
        String location,
        boolean active) {}
