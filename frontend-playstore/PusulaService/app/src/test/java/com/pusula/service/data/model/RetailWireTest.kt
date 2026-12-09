package com.pusula.service.data.model
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.pusula.service.ui.proposal.matchesSale
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test
class RetailWireTest {
    @Test fun searchRequiresBothKindAndMatchingName(){val p=RetailProduct("PART",1,"İç ünite",BigDecimal.ONE,BigDecimal.ONE)
        assertTrue(p.matchesSale("PART"," iç "));assertFalse(p.matchesSale("DEVICE","iç"));assertFalse(p.matchesSale("PART","pompa"))}
    @Test fun cartAndReplayReceiptRoundTrip(){
        val line=RetailLine("PART",42,BigDecimal("0.125"),BigDecimal("80.50"),"",6,"SERVICE")
        val json=JsonParser.parseString(Gson().toJson(RetailOrder(7,"CASH",false,listOf(line)))).asJsonObject
        assertFalse(json["install"].asBoolean);assertEquals(BigDecimal("0.125"),json["lines"].asJsonArray[0].asJsonObject["quantity"].asBigDecimal)
        val receipt=Gson().fromJson("""{"id":4,"requestKey":"retry-key","saleDate":"2026-12-01","total":10.06,"lines":[{"label":"Filtre","quantity":0.125,"warrantyActive":true,"warrantyEnd":"2027-06-01"}]}""",RetailReceipt::class.java)
        assertEquals("retry-key",receipt.requestKey);assertNull(receipt.installationTicketId);assertTrue(receipt.lines.single().warrantyActive);assertEquals(BigDecimal("10.06"),receipt.total)
    }
}
