package com.pusula.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProposalItemDTO {
    @lombok.Getter @lombok.Setter private String lineKind;
    @lombok.Getter @lombok.Setter private Long deviceId;
    @lombok.Getter @lombok.Setter private Integer warrantyMonths;
    @lombok.Getter @lombok.Setter private String warrantyProvider;
    private Long id;
    private Long inventoryId;
    private String description;
    private Integer quantity;
    private BigDecimal unitCost; // Admin-only, will be filtered
    private BigDecimal unitPrice;
    private com.pusula.backend.entity.FxPrice unitFx;
    private com.pusula.backend.entity.FxPrice costFx;
    private BigDecimal totalPrice;
}
