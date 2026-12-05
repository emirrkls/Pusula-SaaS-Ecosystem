package com.pusula.service.data.model

data class TrackedWarranty(val id:String,val source:String,val sourceId:Long,val kind:String,val label:String,
    val months:Int,val defaultTerm:Boolean,val serial:String?,val provider:String?,val start:String?,val end:String?,val status:String) {
    val reference get()=(if(source=="SALE") "Satış #" else "Servis fişi #")+sourceId
    fun matches(query:String,filter:String)= (filter.isEmpty() || status==filter) &&
        (query.isBlank() || listOf(label,serial.orEmpty(),reference).any { it.contains(query,ignoreCase=true) })
}
