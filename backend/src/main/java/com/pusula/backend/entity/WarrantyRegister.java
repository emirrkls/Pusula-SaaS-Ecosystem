package com.pusula.backend.entity;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.util.*;

/** Explicitly documented deliveries outside a quote. Never alters inventory or finance. */
public record WarrantyRegister(List<Entry> entries) {
    public WarrantyRegister {
        entries = List.copyOf(entries);
    }

    public record Entry(
            UUID key,
            String kind,
            String description,
            String serial,
            String provider,
            int months,
            String startDate,
            String endDate) {}

    public WarrantyRegister record(
            UUID key,
            String kind,
            String desc,
            String serial,
            String provider,
            int months,
            LocalDate date) {
        if (key == null
                || !Set.of("DEVICE", "PART").contains(Objects.toString(kind, ""))
                || !Set.of("SERVICE", "MANUFACTURER").contains(Objects.toString(provider, ""))
                || months < 1
                || months > 600
                || desc == null
                || desc.isBlank()
                || desc.strip().length() > 180
                || (serial != null && serial.strip().length() > 128))
            throw new IllegalArgumentException(
                    "Tür, ürün adı, garanti sağlayıcısı ve süreyi kontrol edin.");
        var entry =
                new Entry(
                        key,
                        kind,
                        desc.strip(),
                        Objects.toString(serial, "").strip(),
                        provider,
                        months,
                        date.toString(),
                        date.plusMonths(months).toString());
        for (var old : entries) {
            if (old.key.equals(key)) {
                if (!old.equals(entry))
                    throw new IllegalStateException(
                            "Bu kayıt anahtarı farklı bir garanti için kullanıldı.");
                return this;
            }
            if (!entry.serial.isBlank() && old.serial.equalsIgnoreCase(entry.serial))
                throw new IllegalArgumentException("Bu seri zaten fişte kayıtlı.");
        }
        var next = new ArrayList<>(entries);
        next.add(entry);
        return new WarrantyRegister(next);
    }

    @Converter
    public static class Codec implements AttributeConverter<WarrantyRegister, String> {
        private static final ObjectMapper JSON = new ObjectMapper();

        public String convertToDatabaseColumn(WarrantyRegister v) {
            try {
                return v == null ? null : JSON.writeValueAsString(v);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        public WarrantyRegister convertToEntityAttribute(String v) {
            try {
                return v == null ? null : JSON.readValue(v, WarrantyRegister.class);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
