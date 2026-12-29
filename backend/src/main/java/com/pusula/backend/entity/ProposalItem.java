package com.pusula.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;

import java.math.BigDecimal;

@Entity
@Table(name = "proposal_items")
@SQLDelete(sql = "UPDATE proposal_items SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
public class ProposalItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposal_id", nullable = false)
    private Proposal proposal;

    @Column(nullable = false)
    private String description;

    @Column(name = "inventory_id")
    private Long inventoryId;

    @Column(nullable = false)
    private Integer quantity;

    @Column(name = "unit_cost")
    private BigDecimal unitCost;

    @Column(name = "unit_price", nullable = false)
    private BigDecimal unitPrice;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "currency", column = @Column(name = "unit_currency", length = 3)),
        @AttributeOverride(name = "amount", column = @Column(name = "unit_amount", precision = 12, scale = 2)),
        @AttributeOverride(name = "rate", column = @Column(name = "unit_rate", precision = 12, scale = 6))
    })
    @lombok.Getter @lombok.Setter
    private FxPrice unitFx;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "currency", column = @Column(name = "cost_currency", length = 3)),
        @AttributeOverride(name = "amount", column = @Column(name = "cost_amount", precision = 12, scale = 2)),
        @AttributeOverride(name = "rate", column = @Column(name = "cost_rate", precision = 12, scale = 6))
    })
    @lombok.Getter @lombok.Setter
    private FxPrice costFx;

    @Column(name = "total_price", nullable = false)
    private BigDecimal totalPrice;

    @lombok.Getter @lombok.Setter private String lineKind;
    @lombok.Getter @lombok.Setter private Long deviceId;
    @lombok.Getter @lombok.Setter private Integer warrantyMonths;
    @lombok.Getter @lombok.Setter private String warrantyProvider;

    public ProposalItem() {
    }

    public Proposal getProposal() {
        return proposal;
    }

    public void setProposal(Proposal proposal) {
        this.proposal = proposal;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Long getInventoryId() {
        return inventoryId;
    }

    public void setInventoryId(Long inventoryId) {
        this.inventoryId = inventoryId;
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
