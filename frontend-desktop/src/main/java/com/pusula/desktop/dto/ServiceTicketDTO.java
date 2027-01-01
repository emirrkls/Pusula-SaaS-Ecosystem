package com.pusula.desktop.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class ServiceTicketDTO {
    private String jobType, nextMaintenanceDate;
    private Long equipmentId;
    private Integer maintenanceLeadDays;
    public void setJobType(String value){jobType=value;}
    public String getJobType(){return jobType;}
    public String getNextMaintenanceDate(){return nextMaintenanceDate;}
    public Long getEquipmentId() { return equipmentId; }
    public void setEquipmentId(Long value) { equipmentId = value; }
    public Integer getMaintenanceLeadDays(){return maintenanceLeadDays;}
    private Long id;
    private Long companyId;
    private java.util.List<QuoteLine> quoteLines;
    private BigDecimal quotePartsTotal;

    public java.util.List<QuoteLine> getQuoteLines() {
        return quoteLines == null ? java.util.List.of() : quoteLines;
    }

    public BigDecimal getQuotePartsTotal() {
        return quotePartsTotal == null ? BigDecimal.ZERO : quotePartsTotal;
    }

    private java.util.List<RecordedWarranty> recordedWarranties;

    public java.util.List<RecordedWarranty> getRecordedWarranties() {
        return recordedWarranties == null ? java.util.List.of() : recordedWarranties;
    }

    private java.util.List<WarrantyCard> warrantyCards;

    public java.util.List<WarrantyCard> getWarrantyCards() {
        return warrantyCards == null ? java.util.List.of() : warrantyCards;
    }

    private Long customerId;
    private Long assignedTechnicianId;
    private String status;
    private LocalDateTime scheduledDate;
    private LocalDateTime scheduledEndDate;
    private String workProgressReason;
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
    private String paymentMethod;
    private Long parentTicketId;
    private boolean isWarrantyCall;
    private String customerName; // Display field for table
    private String assignedTechnicianName;
    private Long billingPartyId;
    private String billingPartyName;
    private String billingResponsibility;
    private BigDecimal billingPartyAmount;

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCompanyId() {
        return companyId;
    }

    public void setCompanyId(Long companyId) {
        this.companyId = companyId;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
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
    public String getWorkProgressReason() { return workProgressReason; }
    public void setWorkProgressReason(String value) { workProgressReason = value; }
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

    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
    public Long getBillingPartyId() { return billingPartyId; }
    public void setBillingPartyId(Long billingPartyId) { this.billingPartyId = billingPartyId; }
    public String getBillingPartyName() { return billingPartyName; }
    public void setBillingPartyName(String billingPartyName) { this.billingPartyName = billingPartyName; }
    public String getBillingResponsibility() { return billingResponsibility; }
    public void setBillingResponsibility(String billingResponsibility) { this.billingResponsibility = billingResponsibility; }
    public BigDecimal getBillingPartyAmount() { return billingPartyAmount; }
    public void setBillingPartyAmount(BigDecimal billingPartyAmount) { this.billingPartyAmount = billingPartyAmount; }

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

    public BigDecimal getInvoiceTotal() { return invoiceTotal; }
    public void setInvoiceTotal(BigDecimal invoiceTotal) { this.invoiceTotal = invoiceTotal; }
    public String getDiscountType() { return discountType; }
    public void setDiscountType(String discountType) { this.discountType = discountType; }
    public BigDecimal getDiscountValue() { return discountValue; }
    public void setDiscountValue(BigDecimal discountValue) { this.discountValue = discountValue; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }

    public BigDecimal getOutstandingAmount() { return outstandingAmount; }
    public void setOutstandingAmount(BigDecimal outstandingAmount) { this.outstandingAmount = outstandingAmount; }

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

    public String getAssignedTechnicianName() {
        return assignedTechnicianName;
    }

    public void setAssignedTechnicianName(String assignedTechnicianName) {
        this.assignedTechnicianName = assignedTechnicianName;
    }
}
