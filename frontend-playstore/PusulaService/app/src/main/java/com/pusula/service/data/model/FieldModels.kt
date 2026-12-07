package com.pusula.service.data.model

data class FieldTicketDTO(
    val jobType:String?=null,val equipmentId:Long?=null,val nextMaintenanceDate:String?=null,val maintenanceLeadDays:Int?=null,
    val id: Long,
    val customerId: Long? = null,
    val customerName: String? = null,
    val customerPhone: String? = null,
    val customerAddress: String? = null,
    val customerCoordinates: String? = null,
    val quoteUsageLocked:Boolean?=null,
    val quoteLines:List<QuoteLine>?=null,val quotePartsTotal:Double?=null,val recordedWarranties:List<RecordedWarranty>?=null,
    val customerBalance: Double? = null,
    val assignedTechnicianId: Long? = null,
    val assignedTechnicianName: String? = null,
    val status: String? = null,
    val scheduledDate: String? = null,
    val description: String? = null,
    val notes: String? = null,
    val technicianPrivateNote: String? = null,
    val collectedAmount: Double? = null,
    val paymentMethod: String? = null,
    val isWarrantyCall: Boolean? = null,
    val parentTicketId: Long? = null,
    val createdAt: String? = null,
    val partsTotal: Double? = null,
    val laborFee: Double? = null,
    val invoiceTotal: Double? = null,
    val outstandingAmount: Double? = null,
    val discountType: String? = null,
    val discountValue: Double? = null,
    val discountAmount: Double? = null,
    val billingPartyId: Long? = null,
    val billingPartyName: String? = null,
    val billingPartyAmount: Double? = null
)

data class UsedPartDTO(
    val id: Long? = null,
    val ticketId: Long? = null,
    val inventoryId: Long,
    val partName: String,
    val quantityUsed: Double,
    val sellingPriceSnapshot: Double,
    val unitOfMeasure: String? = null,
    val sourceVehicleId: Long? = null,
    val clientRequestId: String? = null
)

data class CollectionRequest(
    val collectedAmount: Double,
    val paymentMethod: String,
    val laborFee: Double? = null,
    val technicianNote: String? = null,
    val discountType: String = "AMOUNT",
    val discountValue: java.math.BigDecimal = java.math.BigDecimal.ZERO,
    val billingPartyId: Long? = null,
    val billingPartyAmount: java.math.BigDecimal? = null,
    val expectedPartsTotal: java.math.BigDecimal? = null
)

data class AccountPartyOptionDTO(val id: Long, val displayName: String, val partyType: String)

data class TechnicianNoteDTO(
    val id: Long,
    val serviceTicketId: Long,
    val authorUserId: Long? = null,
    val authorName: String,
    val noteType: String,
    val content: String,
    val important: Boolean = false,
    val createdAt: String
)

data class AddTechnicianNoteRequest(val content: String, val important: Boolean = false)

data class SignatureRequest(
    val signature: String
)

data class TechnicianDTO(
    val id: Long,
    val fullName: String? = null,
    val role: String? = null
)

data class ServicePhotoDTO(
    val id: Long,
    val ticketId: Long,
    val url: String,
    val type: String,
    val note: String? = null,
    val uploadedByName: String? = null,
    val uploadedAt: String? = null,
    val serviceDate: String? = null,
    val customerName: String? = null,
    val ticketDescription: String? = null
)

data class AuditLogDTO(
    val id: Long? = null,
    val userName: String? = null,
    val actionType: String? = null,
    val entityType: String? = null,
    val description: String? = null,
    val oldValue: String? = null,
    val newValue: String? = null,
    val timestamp: String? = null
)
