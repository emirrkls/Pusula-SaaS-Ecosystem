package com.pusula.desktop.controller;

import com.pusula.desktop.api.MaintenanceApi.Unit;
import com.pusula.desktop.dto.ServiceTicketDTO;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Device labels may be shared or renamed. Only equipment IDs identify the service history. */
record CustomerDevice(Long id, String label) {
    static final CustomerDevice ALL = new CustomerDevice(null, "Tüm cihazlar");
    static final CustomerDevice MISSING = new CustomerDevice(null, "Cihaz belirtilmemiş");

    @Override public String toString() { return label; }

    boolean matches(ServiceTicketDTO ticket) {
        return this == ALL || Objects.equals(id, ticket.getEquipmentId());
    }

    static Map<Long, CustomerDevice> index(List<Unit> units, List<ServiceTicketDTO> rows) {
        var labels = new LinkedHashMap<Long, String>();
        for (Unit unit : units) {
            if (unit.id() != null) labels.put(unit.id(), name(unit.id(), unit.label()));
        }
        for (var row : rows) {
            var id = row.getEquipmentId();
            if (id != null) labels.putIfAbsent(id, name(id, null));
        }
        var counts = labels.values().stream().map(SearchText::normalize)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        var devices = new LinkedHashMap<Long, CustomerDevice>();
        labels.forEach((id, name) -> devices.put(id, new CustomerDevice(id,
                counts.get(SearchText.normalize(name)) > 1 ? name + " · #" + id : name)));
        return devices;
    }

    private static String name(Long id, String label) {
        return label == null || label.isBlank() ? "Cihaz #" + id : label.strip();
    }

    static String display(Map<Long, CustomerDevice> devices, Long id) {
        if (id == null) return "—";
        CustomerDevice device = devices.get(id);
        return device == null ? name(id, null) : device.label();
    }
}
