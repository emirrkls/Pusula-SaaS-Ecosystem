package com.pusula.backend.service;

import com.pusula.backend.dto.ServiceTicketDTO;
import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql=false,properties={"spring.jpa.hibernate.ddl-auto=create-drop","spring.flyway.enabled=false","spring.sql.init.mode=never"})
@ContextConfiguration(classes=MaintenanceOfficeIntegrationTest.Config.class)
@Transactional(propagation=Propagation.NOT_SUPPORTED)
class MaintenanceOfficeIntegrationTest {
    @org.springframework.context.annotation.Configuration(proxyBeanMethods=false)
    @EnableAutoConfiguration @EntityScan("com.pusula.backend.entity") @EnableJpaRepositories("com.pusula.backend.repository")
    @Import({MaintenanceOffice.class,MaintenanceLifecycle.class})
    static class Config {}
    @Autowired MaintenanceOffice office; @Autowired MaintenanceLifecycle lifecycle;
    @Autowired TransactionTemplate tx; @Autowired CustomerEquipmentRepository units; @Autowired CustomerRepository customers;
    @Autowired ServiceTicketRepository tickets;
    @MockBean ServiceTicketService work; @MockBean AdminNotificationService alerts;
    static final AtomicLong IDs=new AtomicLong(4000);
    Long company,customer; LocalDate day;
    @BeforeEach void setup(){company=IDs.incrementAndGet();day=lifecycle.today();customer=customers.save(Customer.builder().companyId(company).name("Demo").phone("0000").build()).getId();}
    ServiceTicket ticket(JobType type){
        var t=ServiceTicket.builder().companyId(company).customerId(customer).description("Test").status(ServiceTicket.TicketStatus.PENDING).build();t.setJobType(type);return tickets.save(t);
    }
    User user(String role,Long id){return User.builder().id(id).companyId(company).role(role).build();}
    ServiceTicketDTO data(JobType type,String label,int offset,Integer lead){
        var d=new ServiceTicketDTO();d.setJobType(type);d.setNewEquipmentLabel(label);d.setNextMaintenanceDate(day.plusDays(offset));d.setMaintenanceLeadDays(lead);return d;
    }
    ServiceTicket plan(String label,int offset,Integer lead){
        var t=ticket(JobType.INSTALLATION);office.configure(user("COMPANY_ADMIN",1L),t.getId(),data(JobType.INSTALLATION,label,offset,lead));
        return tickets.findById(t.getId()).orElseThrow();
    }
    void close(ServiceTicket t){tx.executeWithoutResult(s->{var locked=tickets.findByIdAndCompanyIdForUpdate(t.getId(),company).orElseThrow();lifecycle.completed(locked);locked.setStatus(ServiceTicket.TicketStatus.COMPLETED);});}
    MaintenanceOffice.Row only(){return office.office(company).get(0);}
    MaintenanceOffice.Change change(MaintenanceOffice.Row row){return new MaintenanceOffice.Change(row.revision(),row.sourceTicketId(),day.plusMonths(2),7,day.plusDays(4).atTime(10,30));}
    @Test void dateIsPerUnitAndOnlyStartsOnCompletion(){
        var a=plan("Salon · split",6,null);var b=plan("Depo · ısı pompası",90,14);
        assertTrue(office.office(company).isEmpty());close(a);close(b);
        var list=office.office(company);assertEquals(2,list.size());assertEquals(day.minusDays(1),list.get(0).notifyOn());assertEquals("UPCOMING",list.get(0).status());
        assertEquals("PLANNED",list.get(list.size()-1).status());assertEquals(day.plusDays(76),list.get(list.size()-1).notifyOn());assertTrue(office.office(company+10000).isEmpty());
        var due=units.due(day,PageRequest.of(0,200));assertTrue(due.stream().anyMatch(r->r[1].equals(a.getEquipmentId())));assertFalse(due.stream().anyMatch(r->r[1].equals(b.getEquipmentId())));
        verifyNoInteractions(alerts);verify(work,never()).createMaintenanceAppointment(any());
    }
    @Test void manualPlanNeverCreatesOrChangesARepairAndAllowsOfficeBooking(){
        var repair=ticket(JobType.REPAIR);var count=tickets.count();
        var res=office.manual(company,new MaintenanceOffice.Manual(customer,null,"  Salon klima ",day.plusDays(30),7));
        var r=only();assertEquals(res.id(),r.id());assertNull(r.sourceTicketId());assertEquals(day.plusDays(23),r.notifyOn());
        assertEquals(count,tickets.count());assertEquals(JobType.REPAIR,tickets.findById(repair.getId()).orElseThrow().getJobType());
        assertThrows(IllegalArgumentException.class,()->office.manual(company,new MaintenanceOffice.Manual(customer,null,"SALON KLİMA",day.plusDays(30),7)));
        assertThrows(IllegalArgumentException.class,()->office.manual(company,new MaintenanceOffice.Manual(customer,r.id(),null,day.plusDays(90),7)));
        office.postpone(company,r.id(),change(r));var fresh=only();assertThrows(IllegalArgumentException.class,()->office.book(company,r.id(),change(r)));
        when(work.createMaintenanceAppointment(any())).thenAnswer(call->{ServiceTicketDTO d=call.getArgument(0);assertEquals(r.id(),d.getEquipmentId());assertEquals(JobType.MAINTENANCE,d.getJobType());d.setId(789L);return d;});
        var cmd=change(fresh);assertEquals(789L,office.book(company,r.id(),cmd).id());assertEquals(789L,office.book(company,r.id(),cmd).id());
        assertThrows(IllegalArgumentException.class,()->office.book(company,r.id(),change(r)));verify(work,times(1)).createMaintenanceAppointment(any());
    }
    @Test void manualPlanValidatesTenantCustomerAndReminderBeforeWriting(){
        var repair=ticket(JobType.REPAIR);var d=new ServiceTicketDTO();d.setNewEquipmentLabel("İç ünite");d.setJobType(JobType.REPAIR);
        office.configure(user("COMPANY_ADMIN",1L),repair.getId(),d);var id=office.equipment(company,customer).get(0).id();
        for(var cmd:List.of(new MaintenanceOffice.Manual(customer+1000,id,null,day.plusDays(5),7),
                new MaintenanceOffice.Manual(customer,id,"Başka",day.plusDays(5),7),
                new MaintenanceOffice.Manual(customer,id,null,day,7),new MaintenanceOffice.Manual(customer,id,null,day.plusDays(5),366))){
            assertThrows(IllegalArgumentException.class,()->office.manual(company,cmd));}
        var cmd=new MaintenanceOffice.Manual(customer,id,null,day.plusDays(5),0);
        assertThrows(IllegalArgumentException.class,()->office.manual(company+1000,cmd));assertTrue(office.office(company).isEmpty());
        office.manual(company,cmd);assertEquals(id,only().id());assertEquals(only().dueDate(),only().notifyOn());assertNull(only().sourceTicketId());
    }
    @Test void lateWorkerRemindsOfficeOnceAndPostponementRearmsIt(){
        var t=plan("Klima",2,1);close(t);var row=only();
        office.notifyOffice(company,row.id(),day);verifyNoInteractions(alerts);
        office.notifyOffice(company,row.id(),day.plusDays(3));office.notifyOffice(company,row.id(),day.plusDays(4));
        verify(alerts,times(1)).notifyCompanyAdmins(eq(company),anyString(),anyString(),any(),any(),eq("MAINTENANCE"),eq(row.id()),isNull());
        assertThrows(IllegalArgumentException.class,()->office.postpone(company,row.id(),change(row)));
        var fresh=only();office.postpone(company,fresh.id(),change(fresh));assertEquals(day.plusMonths(2),only().dueDate());
        close(t);assertEquals(day.plusMonths(2),only().dueDate()); // closing again cannot overwrite an office change
        office.notifyOffice(company,row.id(),day.plusMonths(2));verify(alerts,times(2)).notifyCompanyAdmins(eq(company),anyString(),anyString(),any(),any(),any(),any(),isNull());
    }
    @Test void simultaneousAppointmentCreatesOneUnassignedMaintenanceTicket() throws Exception {
        var t=plan("Mutfak",2,7);close(t);var r=only();var req=change(r);
        when(work.createMaintenanceAppointment(any())).thenAnswer(call->{ServiceTicketDTO d=call.getArgument(0);assertEquals(company,t.getCompanyId());assertEquals(customer,d.getCustomerId());assertEquals(JobType.MAINTENANCE,d.getJobType());
            assertEquals(r.id(),d.getEquipmentId());assertNull(d.getAssignedTechnicianId());assertNull(d.getCollectedAmount());
            var created=ticket(JobType.MAINTENANCE);created.setEquipmentId(r.id());tickets.save(created);d.setId(created.getId());return d;});
        var start=new CountDownLatch(1);
        var executor=Executors.newFixedThreadPool(2);try{
            Callable<Long> booking=()->{start.await();return office.book(company,r.id(),req).id();};
            var a=executor.submit(booking);var b=executor.submit(booking);start.countDown();assertEquals(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS));
        }finally{executor.shutdownNow();}
        verify(work,times(1)).createMaintenanceAppointment(any());var booked=only();assertEquals("BOOKED",booked.status());
        assertThrows(IllegalArgumentException.class,()->office.postpone(company,booked.id(),change(booked)));office.notifyOffice(company,r.id(),day);verifyNoInteractions(alerts);
        tx.executeWithoutResult(s->lifecycle.cancelled(tickets.findById(booked.bookedTicketId()).orElseThrow()));
        assertNull(only().bookedTicketId());assertThrows(IllegalArgumentException.class,()->office.book(company,r.id(),req));
    }
    @Test void rejectsForeignDevicesInvalidDatesAndIneligibleTypesWithoutLeavingOrphanUnits(){
        var t=ticket(JobType.REPAIR);var admin=user("COMPANY_ADMIN",1L);
        for(var type:List.of(JobType.REPAIR,JobType.SURVEY,JobType.OTHER)){
            assertThrows(IllegalArgumentException.class,()->office.configure(admin,t.getId(),data(type,"Olmamalı",1,7)));
        }
        assertThrows(IllegalArgumentException.class,()->office.configure(admin,t.getId(),data(JobType.MAINTENANCE,"Geçmiş",0,7)));
        assertThrows(IllegalArgumentException.class,()->office.configure(admin,t.getId(),data(JobType.MAINTENANCE,"Hatalı",7,366)));
        t.setScheduledDate(day.plusDays(20).atTime(10,0));tickets.save(t);
        assertThrows(IllegalArgumentException.class,()->office.configure(admin,t.getId(),data(JobType.INSTALLATION,"Erken bakım",19,7)));
        assertTrue(office.equipment(company,customer).isEmpty());
        var src=plan("Salon",7,0);
        assertThrows(IllegalArgumentException.class,()->plan(" SALON ",14,7));
        var other=customers.save(Customer.builder().companyId(company).name("İkinci").build());t.setCustomerId(other.getId());tickets.save(t);
        var d=data(JobType.MAINTENANCE,null,10,7);d.setEquipmentId(src.getEquipmentId());
        assertThrows(IllegalArgumentException.class,()->office.configure(admin,t.getId(),d));
        var foreign=user("COMPANY_ADMIN",1L);foreign.setCompanyId(company+1000);assertThrows(IllegalArgumentException.class,()->office.configure(foreign,src.getId(),d));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->office.ticketUnits(user("TECHNICIAN",8L),src.getId()));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->office.configure(user("TECHNICIAN",8L),src.getId(),d));
    }
    @Test void bookedVisitCanCompleteAndRollForwardWithoutDoubleCreatingAPlan(){
        var src=plan("Ünite",1,7);close(src);var r=only();var visit=ticket(JobType.MAINTENANCE);visit.setEquipmentId(r.id());visit.setAssignedTechnicianId(19L);tickets.save(visit);
        tx.executeWithoutResult(s->lifecycle.lock(company,r.id()).setBookedTicketId(visit.getId()));
        var d=data(JobType.MAINTENANCE,null,183,10);d.setEquipmentId(r.id());office.configure(user("TECHNICIAN",19L),visit.getId(),d);
        close(visit);close(visit);var next=only();assertNull(next.bookedTicketId());assertEquals(visit.getId(),next.sourceTicketId());assertEquals(day.plusDays(183),next.dueDate());
        assertThrows(IllegalArgumentException.class,()->office.book(company,r.id(),change(r)));
    }
}
