package com.pusula.service.data.model

data class MaintUnit(val id:Long,val revision:Long,val customerId:Long,val customerName:String?,val customerPhone:String?,val label:String,val dueDate:String?,val notifyOn:String?,val sourceTicketId:Long?,val bookedTicketId:Long?,val status:String)
data class ManualMaintenance(val customerId:Long,val equipmentId:Long?,val label:String?,val date:String,val leadDays:Int)
data class MaintResult(val id:Long)
data class MaintPlan(val jobType:String,val equipmentId:Long?,val newEquipmentLabel:String?,val nextMaintenanceDate:String?,val maintenanceLeadDays:Int?)
data class MaintChange(val revision:Long,val sourceTicketId:Long?,val date:String?,val appointment:String?)
