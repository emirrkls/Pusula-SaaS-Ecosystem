package com.pusula.backend.service;

import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service @RequiredArgsConstructor
public class CustomerWarrantyTracker {
    private final CustomerRepository customers;
    private final ServiceTicketRepository tickets;
    private final ServiceUsedPartRepository parts;
    private final RetailSaleRepository sales;
    private final FeatureService features;
    public record Row(String id,String source,Long sourceId,String kind,String label,int months,boolean defaultTerm,
                      String serial,String provider,LocalDate start,LocalDate end,String status) {}
    static Row row(String source,Long id,WarrantyTerms.Term t,LocalDate today){
        String status=t.end()==null||t.start()==null?"UNKNOWN":today.isBefore(t.start())?"PENDING":
                today.isAfter(t.end())?"EXPIRED":t.end().isAfter(today.plusDays(30))?"ACTIVE":"EXPIRING";
        return new Row(source+"-"+id+"-"+t.ref(),source,id,t.kind(),t.label(),t.months(),t.defaultTerm(),t.serial(),t.provider(),t.start(),t.end(),status);
    }
    @Transactional(readOnly=true)
    public List<Row> list(Long company,Long customer){
        customers.findByIdAndCompanyId(customer,company).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        var flags=features.featuresForCompany(company);
        var today=LocalDate.now(ZoneId.of("Europe/Istanbul"));var rows=new ArrayList<Row>();
        var completedInstallations=new HashMap<Long,LocalDate>();
        if(Boolean.TRUE.equals(flags.get("SERVICE_TICKETS"))){
            var grouped=parts.forCustomerWarranty(company,customer,ServiceTicket.TicketStatus.COMPLETED).stream()
                    .collect(Collectors.groupingBy(p->p.getServiceTicket().getId()));
            for(var t:tickets.findByCompanyIdAndCustomerIdOrderByScheduledDateDescCreatedAtDesc(company,customer)){
                if(t.getStatus()!=ServiceTicket.TicketStatus.COMPLETED)continue;
                completedInstallations.put(t.getId(),WarrantyTerms.delivered(t));
                var terms=WarrantyTerms.ticket(t,grouped.getOrDefault(t.getId(),List.of()));
                for(var term:terms)rows.add(row("TICKET",t.getId(),term,today));
                if(WarrantyTerms.defaultLabor(t))rows.add(row("TICKET",t.getId(),
                        WarrantyTerms.fallback("L","LABOR","İşçilik",12,WarrantyTerms.delivered(t)),today));
            }
        }
        if(Boolean.TRUE.equals(flags.get("COMMERCIAL_DEVICES")))
            for(var sale:sales.findByCompanyIdAndCustomerIdOrderByIdDesc(company,customer))
                for(var term:WarrantyTerms.sale(sale,completedInstallations.containsKey(sale.getInstallationTicketId()),
                        completedInstallations.get(sale.getInstallationTicketId())))rows.add(row("SALE",sale.getId(),term,today));
        rows.sort(Comparator.comparing(Row::end,Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(Row::id));
        return List.copyOf(rows);
    }
}
