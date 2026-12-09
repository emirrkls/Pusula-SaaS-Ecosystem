package com.pusula.desktop.controller;
import com.pusula.desktop.api.RetailApi.*;
import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.List;
class RetailWireTest {
    @Test void searchNeverMixesProductKindsEvenForMatchingNames(){var p=new Product("PART",1L,"İç ünite",BigDecimal.ONE,BigDecimal.ONE);
        assertTrue(p.matches("PART"," iç "));assertFalse(p.matches("DEVICE","iç"));assertFalse(p.matches("PART","pompa"));}
    @Test void cartAndBackdatedShortcutUseTheSameReceiptContract(){
        var gson=new Gson();var line=new Line("DEVICE",1L,BigDecimal.ONE,new BigDecimal("100"),"",6,"SERVICE",new BigDecimal("95"));
        var order=new Order(2L,"CASH",true,List.of(line),"2026-11-30");assertEquals(order,gson.fromJson(gson.toJson(order),Order.class));
        var old=gson.fromJson("{\"id\":1,\"total\":95,\"requestKey\":\"retry-key\",\"lines\":[{\"label\":\"Cihaz\",\"quantity\":1,\"warrantyActive\":true}]}",Receipt.class);
        assertNull(old.installationTicketId());assertEquals("retry-key",old.requestKey());assertTrue(old.lines().get(0).warrantyActive());
    }
}
