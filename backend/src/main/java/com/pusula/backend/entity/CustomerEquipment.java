package com.pusula.backend.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
/** A customer's physical unit, never a stock SKU. One current cycle per unit. */
@Entity @Getter @Setter
@Table(name="customer_equipment",uniqueConstraints=@UniqueConstraint(columnNames={"company_id","customer_id","label_key"}))
public class CustomerEquipment {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Version private long revision;
    @Column(name="company_id",nullable=false) private Long companyId;
    @Column(name="customer_id",nullable=false) private Long customerId;
    @Column(nullable=false,length=160) private String label;
    @Column(name="label_key",nullable=false,length=200) private String labelKey;
    private LocalDate dueDate,notifyOn,notifiedOn;
    private Long sourceTicketId,bookedTicketId;
    public void schedule(Long source,LocalDate due,int days){sourceTicketId=source;dueDate=due;notifyOn=due.minusDays(days);notifiedOn=null;bookedTicketId=null;}
    public void clearCycle(){sourceTicketId=null;dueDate=null;notifyOn=null;notifiedOn=null;bookedTicketId=null;}
}
