package com.pusula.service
import com.pusula.service.data.model.TrackedWarranty
import org.junit.Assert.*
import org.junit.Test

class WarrantyTrackingTest {
    @Test fun searchAndStatusDoNotConfuseDefaultsWithExplicitCover(){
        val w=TrackedWarranty("TICKET-1365-P-42","TICKET",1365,"PART","Sensör",6,true,"ABC",null,"2026-12-05","2027-06-05","EXPIRING")
        assertEquals("Servis fişi #1365",w.reference)
        assertTrue(w.matches("1365",""));assertTrue(w.matches("abc","EXPIRING"))
        assertFalse(w.matches("Sensör","EXPIRED"));assertFalse(w.matches("Kombi",""))
    }
}
