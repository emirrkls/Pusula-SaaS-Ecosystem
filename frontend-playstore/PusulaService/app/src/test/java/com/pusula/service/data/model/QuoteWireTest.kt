package com.pusula.service.data.model

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class QuoteWireTest {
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
