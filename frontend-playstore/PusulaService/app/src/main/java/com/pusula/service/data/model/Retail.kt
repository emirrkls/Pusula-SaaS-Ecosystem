package com.pusula.service.data.model
import java.math.BigDecimal
data class RetailProduct(val kind:String,val id:Long,val label:String,val price:BigDecimal,val stock:BigDecimal,
    val sellingFx:FxPrice? = null) {
    fun priceLabel() = (sellingFx?.let { it.display() + " / " } ?: "") + price.toPlainString() + " TL"
}
data class RetailLine(val kind:String,val productId:Long,val quantity:BigDecimal,val expectedUnitPrice:BigDecimal,val serial:String,val months:Int,val provider:String?)
data class RetailOrder(val customerId:Long,val payment:String,val install:Boolean,val lines:List<RetailLine>)
data class RetailClaim(val ticketId:Long)
data class RetailSold(val warrantyActive:Boolean,val label:String,val quantity:BigDecimal,val warrantyEnd:String?,val serial:String?,val provider:String?)
data class RetailReceipt(val id:Long,val requestKey:String,val saleDate:String,val total:BigDecimal,val installationTicketId:Long?,val lines:List<RetailSold>)
