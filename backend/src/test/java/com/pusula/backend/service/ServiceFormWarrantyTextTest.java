package com.pusula.backend.service;

import com.pusula.backend.entity.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ServiceFormWarrantyTextTest {
    private static TicketPlan.Line line(int key,String kind,String name,int months,Integer used){
        return new TicketPlan.Line(key,kind,null,name,2,BigDecimal.TEN,BigDecimal.ZERO,months,
                months>0?"SERVICE":null,used,"",false);
    }

    @Test void quoteSeparatesDifferentTermsAndPendingFromUndeliveredOrUnused(){
        var t=new ServiceTicket();
        var plan=new TicketPlan(List.of(line(0,"PART","Filtre",24,1),line(1,"LABOR","Montaj",6,1),
                line(2,"LABOR","Bakım",18,1),line(3,"DEVICE","Kullanılmayan",36,0),
                line(4,"PART","Henüz seçilmedi",12,null)),BigDecimal.ZERO,BigDecimal.ZERO,null);
        t.setQuotePlan(plan);
        var pending=ServiceFormWarrantyText.from(t,List.of(),List.of());
        assertEquals(3,pending.entries().size());
        assertTrue(pending.entries().stream().allMatch(s->s.endsWith("Teslimde başlar")));
        assertTrue(pending.fallback().isEmpty());
        t.setQuotePlan(plan.confirm(4,0,"",false).delivered(LocalDate.of(2024,2,29)));
        var delivered=ServiceFormWarrantyText.from(t,List.of(),List.of());
        assertTrue(delivered.entries().get(0).contains("Filtre: 24 ay · Servis · 2024-02-29 / 2026-02-28"));
        assertTrue(delivered.entries().get(1).contains("Montaj: 6 ay") && delivered.entries().get(2).contains("Bakım: 18 ay"));
        assertEquals(3,delivered.entries().size());
    }
    @Test void noDeviceDefaultAndNoInventedDatesOrCardsEvenOnHistoricalTicket() throws Exception {
        var t=new ServiceTicket();var field=ServiceTicket.class.getDeclaredField("itemizedWarrantyTerms");
        field.setAccessible(true);field.set(t,null);
        var s=ServiceFormWarrantyText.from(t,List.of(),List.of());
        assertTrue(s.entries().isEmpty());
        assertTrue(s.fallback().contains("6 (altı) ay") && s.fallback().contains("1 (bir) yıl"));
        assertFalse(s.fallback().contains("cihaz"));assertNull(t.getWarrantyRegister());
    }
}
