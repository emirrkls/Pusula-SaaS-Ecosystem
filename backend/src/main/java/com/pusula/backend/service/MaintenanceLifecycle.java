package com.pusula.backend.service;
import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import com.pusula.backend.dto.ServiceTicketDTO;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class MaintenanceLifecycle {
    final CustomerEquipmentRepository units;
    final CustomerRepository customers;
    final Clock clock;
    public MaintenanceLifecycle(CustomerEquipmentRepository units,CustomerRepository customers,@Value("${app.business.timezone:Europe/Istanbul}") String zone){
        this.units=units;this.customers=customers;clock=Clock.system(ZoneId.of(zone));
    }
    LocalDate today(){return LocalDate.now(clock);}
    static void require(boolean ok,String message){if(!ok)throw new IllegalArgumentException(message);}
    static int lead(Integer days){int n=days==null?7:days;require(n>=0&&n<=365,"Hatırlatma süresi 0–365 gün olmalı.");return n;}
    void checkDate(LocalDate d){require(d!=null&&d.isAfter(today())&&d.getYear()<=9999,"Sonraki bakım ileri bir tarih olmalı.");}
    CustomerEquipment lock(Long company,Long id){return units.findByCompanyIdAndId(company,id).orElseThrow(()->new IllegalArgumentException("Cihaz bulunamadı."));}
    CustomerEquipment newUnit(Long company,Long customer,String raw){
        require(!raw.isBlank() && raw.length()<=160,"Cihaz adı 1–160 karakter olmalı.");
        customers.findByCompanyIdAndId(company,customer).orElseThrow(()->new IllegalArgumentException("Müşteri bulunamadı."));
        var key=java.text.Normalizer.normalize(raw,java.text.Normalizer.Form.NFKC).toLowerCase(Locale.forLanguageTag("tr")).replaceAll("\\s+"," ");
        require(key.length()<=200&&!units.existsByCompanyIdAndCustomerIdAndLabelKey(company,customer,key),"Bu cihaz adı kayıtlı; listeden seçin veya konumla ayırt edin.");
        var e=new CustomerEquipment();e.setCompanyId(company);e.setCustomerId(customer);e.setLabel(raw);e.setLabelKey(key);return units.saveAndFlush(e);
    }
    public void configure(ServiceTicket t,ServiceTicketDTO d){
        String raw=d.getNewEquipmentLabel()==null?"":d.getNewEquipmentLabel().strip();
        require(raw.isEmpty()||d.getEquipmentId()==null,"Kayıtlı cihaz seçin veya yeni cihaz girin.");
        if(d.getEquipmentId()==null && raw.isEmpty())t.setEquipmentId(null);
        if(d.getEquipmentId()!=null){
            var e=lock(t.getCompanyId(),d.getEquipmentId());require(e.getCustomerId().equals(t.getCustomerId()),"Cihaz bu müşteriye ait değil.");t.setEquipmentId(e.getId());
        }
        if(!raw.isEmpty()){
            t.setEquipmentId(newUnit(t.getCompanyId(),t.getCustomerId(),raw).getId());
        }
        if(d.getJobType()!=null)t.setJobType(d.getJobType());
        if(d.getNextMaintenanceDate()!=null){
            require(t.getJobType()!=null&&t.getJobType().canPlanMaintenance()&&t.getEquipmentId()!=null,"Bakım planı için montaj/bakım ve müşteri cihazı seçilmeli.");
            checkDate(d.getNextMaintenanceDate());
            require(t.getScheduledDate()==null || d.getNextMaintenanceDate().isAfter(t.getScheduledDate().toLocalDate()),
                    "Sonraki bakım, servis tarihinden sonra olmalı.");
        }
        t.setNextMaintenanceDate(d.getNextMaintenanceDate());t.setMaintenanceLeadDays(d.getNextMaintenanceDate()==null?null:lead(d.getMaintenanceLeadDays()));
    }
    public void completed(ServiceTicket t){
        if(t.getEquipmentId()==null||t.isMaintenanceApplied())return;
        var e=lock(t.getCompanyId(),t.getEquipmentId());
        boolean booked=t.getId()!=null&&t.getId().equals(e.getBookedTicketId());
        if(booked)e.clearCycle();
        if(t.getNextMaintenanceDate()!=null){
            require(e.getBookedTicketId()==null,"Bu cihazın başka bir bakım randevusu var; yeni tarih vermeden devam edebilirsiniz.");
            e.schedule(t.getId(),t.getNextMaintenanceDate(),lead(t.getMaintenanceLeadDays()));
        }
        if(booked||t.getNextMaintenanceDate()!=null)t.setMaintenanceApplied(true);
    }
    public void cancelled(ServiceTicket t){
        if(t.getEquipmentId()==null)return;
        var e=lock(t.getCompanyId(),t.getEquipmentId());
        if(Objects.equals(e.getBookedTicketId(),t.getId())){e.setBookedTicketId(null);e.setNotifiedOn(null);}
        else if(Objects.equals(e.getSourceTicketId(),t.getId())&&e.getBookedTicketId()==null)e.clearCycle();
    }
}
