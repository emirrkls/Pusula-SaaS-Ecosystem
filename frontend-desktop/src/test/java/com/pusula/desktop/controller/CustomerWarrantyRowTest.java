package com.pusula.desktop.controller;
import com.pusula.desktop.api.RetailApi.WarrantyRow;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CustomerWarrantyRowTest {
    @Test void labelsKeepDefaultDurationSourceSerialAndExpiryTogether(){
        var row=new WarrantyRow("TICKET-1365-P-4","TICKET",1365L,"PART","Demo Sensör",6,true,"S1",null,"2026-12-05","2027-06-05","EXPIRING");
        assertTrue(row.display().contains("Demo Sensör · 6 ay (varsayılan)"));
        assertTrue(row.display().contains("30 gün içinde bitiyor · Servis fişi #1365"));
        assertTrue(row.display().contains("2027-06-05 · Seri: S1"));
    }
}
