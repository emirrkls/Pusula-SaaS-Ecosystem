package com.pusula.backend.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Getter @Setter
@Table(name="retail_sales",uniqueConstraints=@UniqueConstraint(columnNames={"company_id","request_key"}))
public class RetailSale {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="company_id",nullable=false) private Long companyId;
    @Column(nullable=false) private Long customerId;
    @Column(name="request_key",nullable=false) private UUID requestKey;
    @Column(nullable=false,length=64) private String fingerprint;
    @Column(nullable=false) private LocalDate saleDate;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private PaymentMethod payment;
    @Column(nullable=false,precision=19,scale=2) private BigDecimal total;
    private Long installationTicketId;
    private Long sellerId;
    @ElementCollection @CollectionTable(name="retail_sale_lines",joinColumns=@JoinColumn(name="sale_id"))
    @OrderColumn(name="position") private List<Item> lines=new ArrayList<>();
    @Embeddable @Getter @Setter public static class Item {
        private String kind;
        private Long productId;
        private String label;
        @Column(precision=19,scale=3) private BigDecimal quantity;
        @Column(precision=19,scale=2) private BigDecimal unitPrice;
        private String serial;
        private Integer months;
        private String provider;
        private LocalDate warrantyEnd;
        public boolean isWarrantyActive(){return warrantyEnd!=null && !LocalDate.now(java.time.ZoneId.of("Europe/Istanbul")).isAfter(warrantyEnd);}
    }
}
