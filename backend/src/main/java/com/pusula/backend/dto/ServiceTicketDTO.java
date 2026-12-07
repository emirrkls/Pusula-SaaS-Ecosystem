package com.pusula.backend.dto;

import com.pusula.backend.entity.PaymentMethod;
import com.pusula.backend.entity.ServiceTicket.TicketStatus;
import com.pusula.backend.entity.ServiceTicket.WorkProgressReason;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class ServiceTicketDTO {
    @lombok.Getter @lombok.Setter private com.pusula.backend.entity.JobType jobType;
    @lombok.Getter @lombok.Setter private Long equipmentId;
    @lombok.Getter @lombok.Setter private String newEquipmentLabel;
    @lombok.Getter @lombok.Setter private LocalDate nextMaintenanceDate;
    @lombok.Getter @lombok.Setter private Integer maintenanceLeadDays;
    private Long id;

    @lombok.Getter @lombok.Setter
    private java.util.List<com.pusula.backend.entity.TicketPlan.View> quoteLines;

    @lombok.Getter @lombok.Setter private BigDecimal quotePartsTotal;

    @lombok.Getter @lombok.Setter
    private java.util.List<com.pusula.backend.entity.WarrantyRegister.Entry> recordedWarranties;

    @lombok.Getter @lombok.Setter
    private java.util.List<com.pusula.backend.entity.WarrantyCard> warrantyCards;

    @lombok.Getter @lombok.Setter private Boolean quoteUsageLocked;
    private Long customerId;
    private Long assignedTechnicianId;
    private TicketStatus status;
    private LocalDateTime scheduledDate;
    private LocalDateTime scheduledEndDate;
    private WorkProgressReason workProgressReason;
    private String workProgressNote;
    private LocalDateTime lastRescheduledAt;
    private String description;
    private String notes;
    private String technicianPrivateNote;
    private BigDecimal collectedAmount;
    private BigDecimal laborFee;
    private BigDecimal partsTotal;
    private BigDecimal invoiceTotal;
    private String discountType;
    private BigDecimal discountValue;
    private BigDecimal discountAmount;
    private BigDecimal outstandingAmount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime completedAt;
    private LocalDateTime reopenedAt;
    private LocalDate collectionDate;
    private Long parentTicketId;
    private boolean isWarrantyCall;
    private String customerName; // Customer full name for frontend display
    private PaymentMethod paymentMethod;
    private Long billingPartyId;
    private String billingPartyName;
    private String billingResponsibility;
    private BigDecimal billingPartyAmount;
    // Enriched fields for mobile technician view
    private String customerPhone;
    private String customerAddress;
    private String customerCoordinates;
    private java.math.BigDecimal customerBalance; // Outstanding cari balance
    private String assignedTechnicianName;

    public ServiceTicketDTO() {
    }

    public ServiceTicketDTO(Long id, Long customerId, Long assignedTechnicianId, TicketStatus status,
            LocalDateTime scheduledDate, String description, String notes, BigDecimal collectedAmount,
            LocalDateTime createdAt, Long parentTicketId, boolean isWarrantyCall, String customerName,
            PaymentMethod paymentMethod) {
        this.id = id;
        this.customerId = customerId;
        this.assignedTechnicianId = assignedTechnicianId;
        this.status = status;
        this.scheduledDate = scheduledDate;
        this.description = description;
        this.notes = notes;
        this.collectedAmount = collectedAmount;
        this.createdAt = createdAt;
        this.parentTicketId = parentTicketId;
        this.isWarrantyCall = isWarrantyCall;
        this.customerName = customerName;
        this.paymentMethod = paymentMethod;
    }

    public static ServiceTicketDTOBuilder builder() {
        return new ServiceTicketDTOBuilder();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public Long getAssignedTechnicianId() {
        return assignedTechnicianId;
    }

    public void setAssignedTechnicianId(Long assignedTechnicianId) {
        this.assignedTechnicianId = assignedTechnicianId;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public void setStatus(TicketStatus status) {
        this.status = status;
    }

    public LocalDateTime getScheduledDate() {
        return scheduledDate;
    }

    public void setScheduledDate(LocalDateTime scheduledDate) {
        this.scheduledDate = scheduledDate;
    }

    public LocalDateTime getScheduledEndDate() {
        return scheduledEndDate;
    }

    public void setScheduledEndDate(LocalDateTime scheduledEndDate) {
        this.scheduledEndDate = scheduledEndDate;
    }

    public WorkProgressReason getWorkProgressReason() { return workProgressReason; }
    public void setWorkProgressReason(WorkProgressReason value) { workProgressReason = value; }
    public String getWorkProgressNote() { return workProgressNote; }
    public void setWorkProgressNote(String value) { workProgressNote = value; }
    public LocalDateTime getLastRescheduledAt() { return lastRescheduledAt; }
    public void setLastRescheduledAt(LocalDateTime value) { lastRescheduledAt = value; }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getTechnicianPrivateNote() { return technicianPrivateNote; }
    public void setTechnicianPrivateNote(String technicianPrivateNote) { this.technicianPrivateNote = technicianPrivateNote; }

    public BigDecimal getCollectedAmount() {
        return collectedAmount;
    }

    public void setCollectedAmount(BigDecimal collectedAmount) {
        this.collectedAmount = collectedAmount;
    }

    public BigDecimal getLaborFee() { return laborFee; }
    public void setLaborFee(BigDecimal laborFee) { this.laborFee = laborFee; }

    public BigDecimal getPartsTotal() { return partsTotal; }
    public void setPartsTotal(BigDecimal partsTotal) { this.partsTotal = partsTotal; }
    public String getDiscountType() { return discountType; }
    public void setDiscountType(String discountType) { this.discountType = discountType; }
    public BigDecimal getDiscountValue() { return discountValue; }
    public void setDiscountValue(BigDecimal discountValue) { this.discountValue = discountValue; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }

    public BigDecimal getInvoiceTotal() { return invoiceTotal; }
    public void setInvoiceTotal(BigDecimal invoiceTotal) { this.invoiceTotal = invoiceTotal; }

    public BigDecimal getOutstandingAmount() { return outstandingAmount; }
    public void setOutstandingAmount(BigDecimal outstandingAmount) { this.outstandingAmount = outstandingAmount; }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public LocalDateTime getReopenedAt() { return reopenedAt; }
    public void setReopenedAt(LocalDateTime reopenedAt) { this.reopenedAt = reopenedAt; }

    public LocalDate getCollectionDate() {
        return collectionDate;
    }

    public void setCollectionDate(LocalDate collectionDate) {
        this.collectionDate = collectionDate;
    }

    public Long getParentTicketId() {
        return parentTicketId;
    }

    public void setParentTicketId(Long parentTicketId) {
        this.parentTicketId = parentTicketId;
    }

    public boolean isWarrantyCall() {
        return isWarrantyCall;
    }

    public void setWarrantyCall(boolean warrantyCall) {
        isWarrantyCall = warrantyCall;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public Long getBillingPartyId() { return billingPartyId; }
    public void setBillingPartyId(Long billingPartyId) { this.billingPartyId = billingPartyId; }
    public String getBillingPartyName() { return billingPartyName; }
    public void setBillingPartyName(String billingPartyName) { this.billingPartyName = billingPartyName; }
    public String getBillingResponsibility() { return billingResponsibility; }
    public void setBillingResponsibility(String billingResponsibility) { this.billingResponsibility = billingResponsibility; }
    public BigDecimal getBillingPartyAmount() { return billingPartyAmount; }
    public void setBillingPartyAmount(BigDecimal billingPartyAmount) { this.billingPartyAmount = billingPartyAmount; }

    public String getCustomerPhone() { return customerPhone; }
    public void setCustomerPhone(String customerPhone) { this.customerPhone = customerPhone; }

    public String getCustomerAddress() { return customerAddress; }
    public void setCustomerAddress(String customerAddress) { this.customerAddress = customerAddress; }

    public String getCustomerCoordinates() { return customerCoordinates; }
    public void setCustomerCoordinates(String customerCoordinates) { this.customerCoordinates = customerCoordinates; }

    public java.math.BigDecimal getCustomerBalance() { return customerBalance; }
    public void setCustomerBalance(java.math.BigDecimal customerBalance) { this.customerBalance = customerBalance; }

    public String getAssignedTechnicianName() { return assignedTechnicianName; }
    public void setAssignedTechnicianName(String assignedTechnicianName) { this.assignedTechnicianName = assignedTechnicianName; }

    public static class ServiceTicketDTOBuilder {
        private Long id;
        private Long customerId;
        private Long assignedTechnicianId;
        private TicketStatus status;
        private LocalDateTime scheduledDate;
        private LocalDateTime scheduledEndDate;
        private WorkProgressReason workProgressReason;
        private String workProgressNote;
        private LocalDateTime lastRescheduledAt;
        private String description;
        private String notes;
        private String technicianPrivateNote;
        private BigDecimal collectedAmount;
        private BigDecimal laborFee;
        private BigDecimal partsTotal;
        private BigDecimal invoiceTotal;
        private BigDecimal outstandingAmount;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private LocalDateTime completedAt;
        private LocalDateTime reopenedAt;
        private LocalDate collectionDate;
        private Long parentTicketId;
        private boolean isWarrantyCall;
        private String customerName;
        private PaymentMethod paymentMethod;

        ServiceTicketDTOBuilder() {
        }

        public ServiceTicketDTOBuilder id(Long id) {
            this.id = id;
            return this;
        }

        public ServiceTicketDTOBuilder customerId(Long customerId) {
            this.customerId = customerId;
            return this;
        }

        public ServiceTicketDTOBuilder assignedTechnicianId(Long assignedTechnicianId) {
            this.assignedTechnicianId = assignedTechnicianId;
            return this;
        }

        public ServiceTicketDTOBuilder status(TicketStatus status) {
            this.status = status;
            return this;
        }

        public ServiceTicketDTOBuilder scheduledDate(LocalDateTime scheduledDate) {
            this.scheduledDate = scheduledDate;
            return this;
        }

        public ServiceTicketDTOBuilder scheduledEndDate(LocalDateTime scheduledEndDate) {
            this.scheduledEndDate = scheduledEndDate;
            return this;
        }

        public ServiceTicketDTOBuilder workProgressReason(WorkProgressReason value) { workProgressReason = value; return this; }
        public ServiceTicketDTOBuilder workProgressNote(String value) { workProgressNote = value; return this; }
        public ServiceTicketDTOBuilder lastRescheduledAt(LocalDateTime value) { lastRescheduledAt = value; return this; }

        public ServiceTicketDTOBuilder description(String description) {
            this.description = description;
            return this;
        }

        public ServiceTicketDTOBuilder notes(String notes) {
            this.notes = notes;
            return this;
        }

        public ServiceTicketDTOBuilder technicianPrivateNote(String technicianPrivateNote) {
            this.technicianPrivateNote = technicianPrivateNote;
            return this;
        }

        public ServiceTicketDTOBuilder collectedAmount(BigDecimal collectedAmount) {
            this.collectedAmount = collectedAmount;
            return this;
        }

        public ServiceTicketDTOBuilder laborFee(BigDecimal laborFee) { this.laborFee = laborFee; return this; }
        public ServiceTicketDTOBuilder partsTotal(BigDecimal partsTotal) { this.partsTotal = partsTotal; return this; }
        public ServiceTicketDTOBuilder invoiceTotal(BigDecimal invoiceTotal) { this.invoiceTotal = invoiceTotal; return this; }
        public ServiceTicketDTOBuilder outstandingAmount(BigDecimal outstandingAmount) { this.outstandingAmount = outstandingAmount; return this; }

        public ServiceTicketDTOBuilder createdAt(LocalDateTime createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public ServiceTicketDTOBuilder updatedAt(LocalDateTime updatedAt) {
            this.updatedAt = updatedAt;
            return this;
        }

        public ServiceTicketDTOBuilder completedAt(LocalDateTime completedAt) {
            this.completedAt = completedAt;
            return this;
        }

        public ServiceTicketDTOBuilder reopenedAt(LocalDateTime reopenedAt) {
            this.reopenedAt = reopenedAt;
            return this;
        }

        public ServiceTicketDTOBuilder collectionDate(LocalDate collectionDate) {
            this.collectionDate = collectionDate;
            return this;
        }

        public ServiceTicketDTOBuilder parentTicketId(Long parentTicketId) {
            this.parentTicketId = parentTicketId;
            return this;
        }

        public ServiceTicketDTOBuilder isWarrantyCall(boolean isWarrantyCall) {
            this.isWarrantyCall = isWarrantyCall;
            return this;
        }

        public ServiceTicketDTOBuilder customerName(String customerName) {
            this.customerName = customerName;
            return this;
        }

        public ServiceTicketDTOBuilder paymentMethod(PaymentMethod paymentMethod) {
            this.paymentMethod = paymentMethod;
            return this;
        }

        public ServiceTicketDTO build() {
            ServiceTicketDTO dto = new ServiceTicketDTO(id, customerId, assignedTechnicianId, status, scheduledDate, description, notes,
                    collectedAmount, createdAt, parentTicketId, isWarrantyCall, customerName, paymentMethod);
            dto.setUpdatedAt(updatedAt);
            dto.setScheduledEndDate(scheduledEndDate);
            dto.setCompletedAt(completedAt);
            dto.setReopenedAt(reopenedAt);
            dto.setCollectionDate(collectionDate);
            dto.setLaborFee(laborFee);
            dto.setPartsTotal(partsTotal);
            dto.setInvoiceTotal(invoiceTotal);
            dto.setOutstandingAmount(outstandingAmount);
            dto.setTechnicianPrivateNote(technicianPrivateNote);
            dto.setWorkProgressReason(workProgressReason);
            dto.setWorkProgressNote(workProgressNote);
            dto.setLastRescheduledAt(lastRescheduledAt);
            return dto;
        }
    }
}
