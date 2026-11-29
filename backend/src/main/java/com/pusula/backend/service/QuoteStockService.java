package com.pusula.backend.service;

import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

@Service
@RequiredArgsConstructor
public class QuoteStockService {
    private final CommercialDeviceRepository devices;
    private final InventoryRepository parts;
    private final FeatureService features;

    public CommercialDevice device(Long company, Long id) {
        features.checkFeature(company, "COMMERCIAL_DEVICES");
        return devices.findByIdAndCompanyId(id, company)
                .orElseThrow(() -> new IllegalArgumentException("Cihaz bulunamadı."));
    }

    public TicketPlan reserve(Proposal proposal) {
        BigDecimal rate =
                proposal.getTaxRate() == null ? BigDecimal.valueOf(20) : proposal.getTaxRate();
        BigDecimal discount =
                proposal.getDiscount() == null ? BigDecimal.ZERO : proposal.getDiscount();
        if (rate.signum() < 0
                || rate.compareTo(BigDecimal.valueOf(100)) > 0
                || discount.signum() < 0)
            throw new IllegalArgumentException("Teklif vergisi veya iskontosu geçersiz.");
        List<TicketPlan.Line> lines = new ArrayList<>();
        for (var item : proposal.getItems()) {
            String kind = item.getLineKind();
            if (kind == null && item.getInventoryId() != null) kind = "PART";
            if (kind == null)
                throw new IllegalArgumentException(
                        "Eski teklif kalemini düzenleyip türünü seçin: " + item.getDescription());
            lines.add(
                    new TicketPlan.Line(
                            item.getId(),
                            kind,
                            "DEVICE".equals(kind) ? item.getDeviceId() : item.getInventoryId(),
                            item.getDescription(),
                            item.getQuantity(),
                            item.getUnitPrice(),
                            Objects.requireNonNullElse(item.getUnitCost(), BigDecimal.ZERO),
                            Objects.requireNonNullElse(item.getWarrantyMonths(), 0),
                            item.getWarrantyProvider(),
                            null,
                            "",
                            false));
        }
        var agreed =
                lines.stream()
                        .map(l -> l.unitPrice().multiply(BigDecimal.valueOf(l.planned())))
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .multiply(BigDecimal.ONE.add(rate.movePointLeft(2)));
        if (discount.compareTo(agreed) > 0)
            throw new IllegalArgumentException("İskonto teklif toplamını aşamaz.");
        TicketPlan plan = new TicketPlan(lines, rate, discount, null);
        stock(proposal.getCompanyId(), plan, Mode.RESERVE);
        return plan;
    }

    public enum Mode {
        RESERVE,
        CANCEL,
        DELIVER
    }

    // All callers hold the ticket/proposal lock and transaction. Fixed ordering avoids
    // opposite-order deadlocks.
    public void stock(Long company, TicketPlan plan, Mode mode) {
        if (plan.deliveredOn() != null) return;
        for (String kind : List.of("DEVICE", "PART")) {
            var delta = new TreeMap<Long, Integer>();
            for (var l : plan.lines())
                if (kind.equals(l.kind())) {
                    int q =
                            switch (mode) {
                                case RESERVE -> -l.planned();
                                case CANCEL -> l.planned();
                                case DELIVER -> l.planned() - Objects.requireNonNull(l.used());
                            };
                    if (q != 0) delta.merge(l.sourceId(), q, Math::addExact);
                }
            for (var e : delta.entrySet()) {
                if (kind.equals("DEVICE")) {
                    var d =
                            (mode == Mode.RESERVE
                                            ? devices.findByIdAndCompanyIdForUpdate(
                                                    e.getKey(), company)
                                            : devices.includingDeletedForReturn(
                                                    e.getKey(), company))
                                    .orElseThrow(
                                            () ->
                                                    new IllegalArgumentException(
                                                            "Ayrılan cihaz bulunamadı."));
                    if (mode != Mode.RESERVE && d.isDeleted()) d.setDeleted(false);
                    int next = Math.addExact(d.getQuantity(), e.getValue());
                    if (next < 0)
                        throw new IllegalArgumentException(d.getModel() + " için stok yetersiz.");
                    d.setQuantity(next);
                } else {
                    var p =
                            (mode == Mode.RESERVE
                                            ? parts.findByIdAndCompanyIdForUpdate(
                                                    e.getKey(), company)
                                            : parts.findIncludingDeletedByIdAndCompanyIdForUpdate(
                                                    e.getKey(), company))
                                    .orElseThrow(
                                            () ->
                                                    new IllegalArgumentException(
                                                            "Ayrılan parça bulunamadı."));
                    if (p.isDeleted() && mode != Mode.RESERVE) {
                        var active =
                                p.getBarcode() == null || p.getBarcode().isBlank()
                                        ? Optional.<Inventory>empty()
                                        : parts.findActiveBarcodeReplacementForUpdate(
                                                p.getBarcode(), company, p.getId());
                        if (active.isPresent()) {
                            p = active.get();
                        } else {
                            p.setDeleted(false);
                        }
                    }
                    var next = p.getQuantity().add(BigDecimal.valueOf(e.getValue()));
                    if (next.signum() < 0)
                        throw new IllegalArgumentException(
                                p.getPartName() + " için stok yetersiz.");
                    p.setQuantity(next);
                }
            }
        }
    }
}
