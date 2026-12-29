package com.pusula.desktop.dto;

import java.math.BigDecimal;

public class ProposalItemDTO {
    private String lineKind;
    private Long deviceId;
    private Integer warrantyMonths;
    private String warrantyProvider;

    public String getLineKind() {
        return lineKind;
    }

    public void setLineKind(String v) {
        lineKind = v;
    }

    public Long getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(Long v) {
        deviceId = v;
    }

    public Integer getWarrantyMonths() {
        return warrantyMonths;
    }

    public void setWarrantyMonths(Integer v) {
        warrantyMonths = v;
    }

    public String getWarrantyProvider() {
        return warrantyProvider;
    }

    public void setWarrantyProvider(String v) {
        warrantyProvider = v;
    }

    private Long id;
    private Long inventoryId;
    private String description;
    private Integer quantity;
    private BigDecimal unitCost;
    private BigDecimal unitPrice;
    @lombok.Getter @lombok.Setter private FxPrice unitFx;
    @lombok.Getter @lombok.Setter private FxPrice costFx;
    private BigDecimal totalPrice;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getInventoryId() {
        return inventoryId;
    }

    public void setInventoryId(Long inventoryId) {
        this.inventoryId = inventoryId;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public void setUnitCost(BigDecimal unitCost) {
        this.unitCost = unitCost;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public BigDecimal getTotalPrice() {
        return totalPrice;
    }

    public void setTotalPrice(BigDecimal totalPrice) {
        this.totalPrice = totalPrice;
    }
}
