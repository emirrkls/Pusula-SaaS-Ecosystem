package com.pusula.backend.service;

import com.pusula.backend.dto.ServiceTicketDTO;
import com.pusula.backend.entity.*;
import com.pusula.backend.repository.ServiceTicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import static com.pusula.backend.service.MaintenanceLifecycle.require;

@Service
@Transactional
public class MaintenanceOffice {
    private final MaintenanceLifecycle plans;
    private final ServiceTicketRepository tickets;
    private final ServiceTicketService work;
    private final AdminNotificationService notifications;
    public MaintenanceOffice(MaintenanceLifecycle plans, ServiceTicketRepository tickets, ServiceTicketService work, AdminNotificationService notifications) {
        this.plans=plans; this.tickets=tickets; this.work=work; this.notifications=notifications;
    }
    public record Row(Long id, long revision, Long customerId, String customerName, String customerPhone, String label, LocalDate dueDate,
                      LocalDate notifyOn, Long sourceTicketId, Long bookedTicketId, String status){}
    public record Change(Long revision, Long sourceTicketId, LocalDate date, Integer leadDays, LocalDateTime appointment){}
    public record Result(Long id){}
    private Row row(CustomerEquipment e, String name,String phone) {
        String status=e.getDueDate()==null?"NONE":e.getBookedTicketId()!=null?"BOOKED":
            e.getDueDate().isBefore(plans.today())?"OVERDUE":e.getNotifyOn().isAfter(plans.today())?"PLANNED":"UPCOMING";
        return new Row(e.getId(),e.getRevision(),e.getCustomerId(),name,phone,e.getLabel(),e.getDueDate(),e.getNotifyOn(),e.getSourceTicketId(),e.getBookedTicketId(),status);
    }
    @Transactional(readOnly=true)
    public List<Row> office(Long company){return plans.units.office(company).stream().map(r->row((CustomerEquipment)r[0],(String)r[1],(String)r[2])).toList();}
    @Transactional(readOnly=true)
    public List<Row> equipment(Long company,Long customer){
        require(plans.customers.findByIdAndCompanyId(customer,company).isPresent(),"Müşteri bulunamadı.");
        return plans.units.findByCompanyIdAndCustomerIdOrderByLabel(company,customer).stream().map(e->row(e,null,null)).toList();
    }
    private void requireAccess(User user,ServiceTicket t) {
        if ("TECHNICIAN".equals(user.getRole()) && !Objects.equals(user.getId(),t.getAssignedTechnicianId()))
            throw new org.springframework.security.access.AccessDeniedException("Yalnız atandığınız fişte cihaz planlayabilirsiniz.");
    }
    public List<Row> ticketUnits(User user,Long id){
        var t=tickets.findByIdAndCompanyIdForUpdate(id,user.getCompanyId()).orElseThrow(()->new IllegalArgumentException("Fiş bulunamadı."));
        requireAccess(user,t);return equipment(user.getCompanyId(),t.getCustomerId());
    }
    public ServiceTicketDTO configure(User user,Long id,ServiceTicketDTO d){
        Long company=user.getCompanyId();
        var t=tickets.findByIdAndCompanyIdForUpdate(id,company).orElseThrow(()->new IllegalArgumentException("Fiş bulunamadı."));
        requireAccess(user,t);
        require(!t.isMaintenanceApplied(),"Bu fişin bakım planı zaten uygulandı. Tarihi Bakım takibinden değiştirin.");
        require(t.getStatus()!=ServiceTicket.TicketStatus.CANCELLED&&t.getStatus()!=ServiceTicket.TicketStatus.COMPLETED,"Planı fişi tamamlamadan önce düzenleyin.");
        if(t.getEquipmentId()!=null&&Objects.equals(plans.lock(company,t.getEquipmentId()).getBookedTicketId(),id)){
            require(d.getJobType()==JobType.MAINTENANCE && Objects.equals(d.getEquipmentId(),t.getEquipmentId()) && (d.getNewEquipmentLabel()==null||d.getNewEquipmentLabel().isBlank()),"Bakım randevusunun cihazı ve türü değiştirilemez.");
        }
        plans.configure(t,d);return work.getTicketById(id);
    }
    public record Manual(Long customerId,Long equipmentId,String label,LocalDate date,Integer leadDays){}
    public Result manual(Long company,Manual p){
        require(p!=null && p.customerId()!=null,"Müşteri seçin.");
        plans.checkDate(p.date());int lead=MaintenanceLifecycle.lead(p.leadDays());
        String label=Objects.toString(p.label(),"").strip();
        require((p.equipmentId()==null)!=label.isEmpty(),"Kayıtlı cihaz seçin veya yeni cihaz girin.");
        var e=p.equipmentId()==null?plans.newUnit(company,p.customerId(),label):plans.lock(company,p.equipmentId());
        require(Objects.equals(e.getCustomerId(),p.customerId()),"Cihaz bu müşteriye ait değil.");
        require(e.getDueDate()==null && e.getBookedTicketId()==null,"Bu cihazın zaten bakım planı var. Takvimden erteleyebilir veya randevu oluşturabilirsiniz.");
        e.schedule(null,p.date(),lead);return new Result(e.getId());
    }
    private CustomerEquipment cycle(Long company,Long id,Change c){
        var e=plans.lock(company,id);
        require(c.revision()!=null && Objects.equals(e.getSourceTicketId(),c.sourceTicketId()) && e.getDueDate()!=null,"Bakım dönemi değişti; listeyi yenileyin.");
        return e;
    }
    private void revision(CustomerEquipment e,Change c){require(c.revision()!=null&&e.getRevision()==c.revision(),"Bakım kaydı değişti; listeyi yenileyin.");}
    public Result postpone(Long company,Long id,Change c){
        var e=cycle(company,id,c);revision(e,c);require(e.getBookedTicketId()==null,"Randevulu işin tarihini servis fişinden değiştirin.");
        plans.checkDate(c.date());int days=c.leadDays()==null?Math.toIntExact(java.time.temporal.ChronoUnit.DAYS.between(e.getNotifyOn(),e.getDueDate())):MaintenanceLifecycle.lead(c.leadDays());
        if(!Objects.equals(e.getDueDate(),c.date())||!Objects.equals(e.getNotifyOn(),c.date().minusDays(days)))e.schedule(e.getSourceTicketId(),c.date(),days);
        return new Result(id);
    }
    public Result book(Long company,Long id,Change c){
        var e=cycle(company,id,c);
        if(e.getBookedTicketId()!=null){
            // Manual cycles share a null source. Only the booking revision (or its exact replay) is current.
            require(e.getSourceTicketId()!=null || c.revision()==e.getRevision() || c.revision()==e.getRevision()-1,"Bakım dönemi değişti; listeyi yenileyin.");
            return new Result(e.getBookedTicketId());
        }
        revision(e,c);
        require(c.appointment()!=null&&c.appointment().isAfter(LocalDateTime.now(plans.clock)),"Randevu için ileri bir tarih ve saat seçin.");
        var t=new ServiceTicketDTO();t.setCustomerId(e.getCustomerId());t.setEquipmentId(id);t.setJobType(JobType.MAINTENANCE);
        t.setDescription("Periyodik bakım: "+e.getLabel());t.setScheduledDate(c.appointment());
        var created=work.createMaintenanceAppointment(t);e.setBookedTicketId(created.getId());return new Result(created.getId());
    }
    public void notifyOffice(Long company,Long id,LocalDate day){
        var e=plans.lock(company,id);
        if(e.getBookedTicketId()!=null||e.getNotifiedOn()!=null||e.getNotifyOn()==null||e.getNotifyOn().isAfter(day))return;
        var customer=plans.customers.findByIdAndCompanyId(e.getCustomerId(),company);if(customer.isEmpty())return;
        notifications.notifyCompanyAdmins(company,"Bakım için müşteriyi arayın",customer.get().getName()+" · "+e.getLabel()+" · Bakım tarihi: "+e.getDueDate(),
            Notification.NotificationType.INFO,Notification.NotificationCategory.GENERAL,"MAINTENANCE",id,null);
        e.setNotifiedOn(day);
    }
}
