package com.pusula.backend.service;

import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerWarrantyTrackerTest {
    final CustomerRepository customers=mock(CustomerRepository.class);
    final ServiceTicketRepository tickets=mock(ServiceTicketRepository.class);
    final ServiceUsedPartRepository parts=mock(ServiceUsedPartRepository.class);
    final RetailSaleRepository sales=mock(RetailSaleRepository.class);
    final FeatureService features=mock(FeatureService.class);
    final CustomerWarrantyTracker tracker=new CustomerWarrantyTracker(customers,tickets,parts,sales,features);
    @Test void refusesForeignOrMissingCustomerBeforeReadingAnyHistory(){
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->tracker.list(7L,9L));
        verifyNoInteractions(parts,tickets,sales,features);
    }
    @Test void featureFlagsDoNotLeakSalesOrTickets(){
        when(customers.findByIdAndCompanyId(9L,7L)).thenReturn(Optional.of(new Customer()));
        when(features.featuresForCompany(7L)).thenReturn(Map.of());
        assertTrue(tracker.list(7L,9L).isEmpty());verifyNoInteractions(parts,tickets,sales);
    }
    @Test void endDayIsCoveredAndUnknownDatesAreNotActive(){
        var day=LocalDate.of(2026,6,5);
        for(var offset:List.of(-1,0,30,31)){
            var end=day.plusDays(offset);var t=WarrantyTerms.fallback("P-1","PART","Pompa",6,end.minusMonths(6));
            var s=CustomerWarrantyTracker.row("TICKET",4L,t,day).status();
            assertEquals(offset<0?"EXPIRED":offset>30?"ACTIVE":"EXPIRING",s);
        }
        assertEquals("UNKNOWN",CustomerWarrantyTracker.row("TICKET",4L,WarrantyTerms.fallback("P","PART","P",6,null),day).status());
    }
    @Test void twoIdenticallyNamedLinesAndPartialSerialCoverageAreNotMerged(){
        var day=LocalDate.of(2026,1,31);var ticket=ServiceTicket.builder().id(8L).status(ServiceTicket.TicketStatus.COMPLETED).build();
        ticket.setCompletedAt(day.atStartOfDay());
        ticket.setWarrantyRegister(new WarrantyRegister(List.of()).record(UUID.randomUUID(),"PART","Filtre","ABC","SERVICE",12,day,11L));
        var inventory=new Inventory();inventory.setPartName("Filtre");
        var p=new ServiceUsedPart(11L,1L,ticket,inventory,new BigDecimal("2"),BigDecimal.ZERO);
        var q=new ServiceUsedPart(12L,1L,ticket,inventory,BigDecimal.ONE,BigDecimal.ZERO);
        var list=WarrantyTerms.ticket(ticket,List.of(p,q));assertEquals(3,list.size());
        assertEquals("ABC",list.get(0).serial());assertFalse(list.get(0).defaultTerm());
        assertEquals("Filtre (kalan: 1)",list.get(1).label());assertEquals("Filtre",list.get(2).label());
        assertEquals(6,list.get(1).months());assertEquals(day.plusMonths(6),list.get(2).end());
        assertEquals(1,ticket.getWarrantyRegister().entries().size());
    }
    @Test void installationSaleIsListedOnceAndStandaloneUnguaranteedDeviceGetsNoWarranty(){
        when(customers.findByIdAndCompanyId(9L,7L)).thenReturn(Optional.of(new Customer()));
        when(features.featuresForCompany(7L)).thenReturn(Map.of("COMMERCIAL_DEVICES",true,"SERVICE_TICKETS",true));
        var closed=ServiceTicket.builder().id(17L).status(ServiceTicket.TicketStatus.COMPLETED).build();closed.setCompletedAt(LocalDateTime.of(2026,3,1,12,0));
        when(tickets.findByCompanyIdAndCustomerIdOrderByScheduledDateDescCreatedAtDesc(7L,9L)).thenReturn(List.of(closed));
        var sale=new RetailSale();sale.setId(7L);sale.setSaleDate(LocalDate.of(2026,2,1));sale.setInstallationTicketId(17L);
        var device=new RetailSale.Item();device.setKind("DEVICE");device.setLabel("Kombi");device.setMonths(24);device.setWarrantyEnd(sale.getSaleDate().plusMonths(24));sale.getLines().add(device);
        var no=new RetailSale.Item();no.setKind("DEVICE");no.setLabel("Diğer");sale.getLines().add(no);
        var freePart=new RetailSale.Item();freePart.setKind("PART");freePart.setLabel("Set");sale.getLines().add(freePart);
        when(sales.findByCompanyIdAndCustomerIdOrderByIdDesc(7L,9L)).thenReturn(List.of(sale));
        var rows=tracker.list(7L,9L);assertEquals(3,rows.size());
        assertEquals(1,rows.stream().filter(w->"Kombi".equals(w.label())&&w.start().equals(sale.getSaleDate())).count());
        assertTrue(rows.stream().anyMatch(w->"Set".equals(w.label())&&w.months()==6&&w.defaultTerm()));
        assertTrue(rows.stream().noneMatch(w->"Diğer".equals(w.label())));
        sale.setInstallationTicketId(null);
        assertEquals(1,WarrantyTerms.sale(sale,false,null).size());
        assertTrue(rows.stream().anyMatch(w->"Set".equals(w.label())&&w.start().equals(LocalDate.of(2026,3,1))));
        closed.setStatus(ServiceTicket.TicketStatus.CANCELLED);sale.setInstallationTicketId(17L);
        assertTrue(tracker.list(7L,9L).stream().noneMatch(w->"Set".equals(w.label())));
    }
}
