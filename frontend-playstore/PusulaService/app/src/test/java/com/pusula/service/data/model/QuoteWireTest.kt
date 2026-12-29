package com.pusula.service.data.model

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class QuoteWireTest {
    @Test
    fun priceFieldsRoundPerUnitAndKeepProposalCurrencyOnEdit() {
        val price = PriceDraft("EUR", "870,50", "42.125").parse()!!
        assertEquals("36669.81", price.lira().toPlainString())
        assertEquals("1.741,00 EUR", price.display(2))
        assertEquals("1.01", PriceDraft("GBP","1","1,005").parse()!!.lira().toPlainString())
        assertEquals("42.00", PriceDraft("TRY","42","").parse()!!.lira().toPlainString())
        listOf("0","-1","","1e2","2.1234567","NaN").forEach { assertNull(PriceDraft("USD","1",it).parse()) }
        assertNull(PriceDraft("EUR","1,123","42").parse())
        assertNull(PriceDraft("EUR","9999999999","42").parse())
        val item = ProposalItemDTO(description="Cihaz", quantity=2, unitPrice=36669.81, unitFx=price)
        val dto = Gson().fromJson(Gson().toJson(item),ProposalItemDTO::class.java)
        assertEquals(price.lira(),PriceDraft.from(dto.unitFx,dto.unitPrice.toBigDecimal()).parse()!!.lira())
        assertEquals("EUR",dto.unitFx!!.currency)
    }

    @Test
    fun legacyAndNewTicketsDecodeWithoutInventingAWarranty() {
        val g = Gson()
        assertNull(g.fromJson("""{"id":1}""", FieldTicketDTO::class.java).quoteLines)
        val t =
            g.fromJson(
                """{"id":2,"quotePartsTotal":120.25,"quoteLines":[{"key":6,"kind":"DEVICE","description":"Pompa","planned":2,"used":1,"serials":"P-1","warrantyMonths":24,"covered":false,"amount":120.25}]}""",
                FieldTicketDTO::class.java,
            )
        assertEquals(120.25, t.quotePartsTotal!!, 0.001)
        assertNull(t.quoteLines!!.single().startDate)
        assertEquals("P-1", t.quoteLines!!.single().serials)
    }

    @Test
    fun editPreservesInventoryIdentityAndTerms() {
        val g = Gson()
        val item =
            g.fromJson(
                """{"id":7,"lineKind":"PART","inventoryId":9,"warrantyMonths":6,"warrantyProvider":"SERVICE","description":"Filtre","quantity":2,"unitPrice":12.5}""",
                ProposalItemDTO::class.java,
            )
        val changed = g.fromJson(g.toJson(item.copy(quantity = 1)), ProposalItemDTO::class.java)
        assertEquals(9L, changed.inventoryId)
        assertEquals(6, changed.warrantyMonths)
        assertEquals("SERVICE", changed.warrantyProvider)
    }
}
