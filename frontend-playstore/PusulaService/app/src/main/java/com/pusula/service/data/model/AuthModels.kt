package com.pusula.service.data.model

import com.google.gson.annotations.SerializedName

data class AuthRequest(
    val username: String,
    val password: String,
    val orgCode: String? = null
)

data class RegisterRequest(
    val email: String? = null,
    val username: String? = null,
    val password: String,
    val fullName: String,
    val authType: String = "INDIVIDUAL"
)

data class GoogleAuthRequest(
    val idToken: String,
    val preferredUsername: String? = null
)

/** Partial JSON from GET /api/auth/feature-context (token optional). */
data class AuthProfileResponse(
    val role: String? = null,
    val fullName: String? = null,
    val companyId: Long? = null,
    val companyName: String? = null
)

/** JSON from GET /api/subscription/my-context */
data class SubscriptionContextDto(
    val planType: String? = null,
    val features: Map<String, Boolean>? = null,
    val quota: QuotaDTO? = null,
    @SerializedName(value = "isReadOnly", alternate = ["readOnly"])
    val isReadOnly: Boolean? = null,
    val trialDaysRemaining: Int? = null
)

data class AuthResponse(
    val token: String,
    val role: String,
    val fullName: String? = null,
    val companyId: Int? = null,
    val companyName: String? = null,
    val planType: String? = null,
    val features: Map<String, Boolean>? = null,
    val quota: QuotaDTO? = null,
    // Jackson's boolean getter emits readOnly; older/context responses use isReadOnly.
    @SerializedName(value = "readOnly", alternate = ["isReadOnly"])
    val isReadOnly: Boolean? = null,
    val trialDaysRemaining: Int? = null
)

data class QuotaDTO(
    val maxCompanyAdmins: Int = 0,
    val maxTechnicians: Int,
    val maxCustomers: Int,
    val maxMonthlyTickets: Int,
    val maxMonthlyProposals: Int,
    val maxInventoryItems: Int,
    val storageLimitMb: Int,
    val maxVehicles: Int = 0,
    val maxCommercialDevices: Int = 0,
    val auditRetentionDays: Int? = null,
    val currentCompanyAdmins: Int = 0,
    val currentTechnicians: Int,
    val currentCustomers: Int,
    val currentMonthlyTickets: Int,
    val currentMonthlyProposals: Int,
    val currentInventoryItems: Int,
    val currentStorageMb: Int,
    val currentVehicles: Int = 0,
    val currentCommercialDevices: Int = 0
)

data class QuoteLine(val key:Long,val kind:String,val description:String,val planned:Int,val used:Int?,val serials:String?,val covered:Boolean,val warrantyMonths:Int,val provider:String?,val startDate:String?,val endDate:String?,val amount:Double)
data class QuoteDevice(val id:Long,val brand:String,val model:String,val sellingPrice:Double?,
    val buyingPrice:java.math.BigDecimal? = null, val buyingFx:FxPrice? = null, val sellingFx:FxPrice? = null)
data class WarrantyCard(val ref:String,val kind:String,val description:String,val serial:String,val provider:String,val startDate:String,val endDate:String,val location:String?,val active:Boolean)
data class LineUse(val used:Int,val serials:String,val covered:Boolean)
data class RecordedWarranty(val key:String,val kind:String,val description:String,val serial:String,val provider:String,val startDate:String,val endDate:String,val months:Int)
data class WarrantyRequest(val kind:String,val description:String,val serial:String,val provider:String,val months:Int,val usedPartId:Long?=null)
data class ServiceTicketDTO(
    val jobType:String?=null,val equipmentId:Long?=null,val nextMaintenanceDate:String?=null,val maintenanceLeadDays:Int?=null,
    val id: Long,
    val customerId: Long? = null,
    val description: String? = null,
    val notes: String? = null,
    val technicianPrivateNote: String? = null,
    val status: String? = null,
    val scheduledDate: String? = null,
    val customerName: String? = null,
    val customerPhone: String? = null,
    val customerAddress: String? = null,
    val assignedTechnicianId: Long? = null,
    val assignedTechnicianName: String? = null,
    val collectedAmount: Double? = null,
    val paymentMethod: String? = null,
    val isWarrantyCall: Boolean? = null,
    val parentTicketId: Long? = null,
    val quoteLines:List<QuoteLine>?=null,val quotePartsTotal:Double?=null,val recordedWarranties:List<RecordedWarranty>?=null,val warrantyCards:List<WarrantyCard>?=null,
    val completedAt: String? = null,
    val partsTotal: Double? = null,
    val laborFee: Double? = null,
    val invoiceTotal: Double? = null,
    val outstandingAmount: Double? = null,
    val discountType: String? = null,
    val discountValue: Double? = null,
    val discountAmount: Double? = null,
    val billingPartyId: Long? = null,
    val billingPartyName: String? = null,
    val billingPartyAmount: Double? = null,
    val createdAt: String? = null
)

data class PlanDTO(
    val id: Int,
    val name: String,
    val displayName: String,
    val priceMonthly: Double? = null,
    val priceYearly: Double? = null,
    val maxCompanyAdmins: Int? = null,
    val maxTechnicians: Int? = null,
    val maxCustomers: Int? = null,
    val maxMonthlyTickets: Int? = null,
    val maxMonthlyProposals: Int? = null,
    val maxInventoryItems: Int? = null,
    val storageLimitMb: Int? = null,
    val maxVehicles: Int? = null,
    val maxCommercialDevices: Int? = null,
    val auditRetentionDays: Int? = null,
    val features: Map<String, Boolean> = emptyMap()
)

data class InventoryItemDTO(
    val id: Long,
    val partName: String,
    val quantity: Double,
    val buyPrice: Double? = null,
    val sellPrice: Double? = null,
    val criticalLevel: Double? = null,
    val unitOfMeasure: String? = null,
    val brand: String? = null,
    val category: String? = null,
    val barcode: String? = null
)

val InventoryItemDTO.unitCode: String get() = unitOfMeasure ?: "ADET"
val InventoryItemDTO.unitLabel: String get() = when (unitCode) {
    "KG" -> "kg"; "GRAM" -> "gr"; "METRE" -> "m"; "LITRE" -> "lt"; else -> "adet"
}
val InventoryItemDTO.allowsFractionalQuantity: Boolean get() = unitCode != "ADET"

data class FinancialSummaryDTO(
    val totalIncome: Double,
    val totalExpense: Double,
    val netProfit: Double,
    val ticketCount: Int,
    val completedCount: Int,
    val pendingCount: Int
)
