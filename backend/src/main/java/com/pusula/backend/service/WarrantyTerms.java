package com.pusula.backend.service;

import com.pusula.backend.entity.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Read-only projection. Defaults never create stored agreements, claims or accounting entries. */
final class WarrantyTerms {
    record Term(String ref,String kind,String label,int months,boolean defaultTerm,String provider,String serial,
                LocalDate start,LocalDate end) {}
    private static LocalDate date(String value){return value==null?null:LocalDate.parse(value);}
    static String partName(ServiceUsedPart p){
        if(p.getInventory()!=null && p.getInventory().getPartName()!=null && !p.getInventory().getPartName().isBlank())
            return p.getInventory().getPartName();
        return p.getInventoryId()!=null?"Arşiv parçası #"+p.getInventoryId():"Yedek Parça"+(p.getId()==null?"":" (satır #"+p.getId()+")");
    }
    static Term fallback(String ref,String kind,String label,int months,LocalDate start){
        return new Term(ref,kind,label,months,true,null,null,start,start==null?null:start.plusMonths(months));
    }
    static boolean defaultLabor(ServiceTicket t){
        if(t.getWarrantyRegister()!=null && t.getWarrantyRegister().entries().stream().anyMatch(e->"LABOR".equals(e.kind())))return false;
        var p=t.getQuotePlan();
        return p==null || (t.getLaborFee()!=null&&t.getLaborFee().compareTo(p.total(true))>0);
    }
    static LocalDate delivered(ServiceTicket t){
        // updatedAt can change when notes are edited. Do not invent dates for historical records.
        return t.getStatus()==ServiceTicket.TicketStatus.COMPLETED && t.getCompletedAt()!=null ? t.getCompletedAt().toLocalDate():null;
    }
    static List<Term> ticket(ServiceTicket t,List<ServiceUsedPart> parts){
        var result=new ArrayList<Term>();
        var coverage=new HashMap<Long,List<WarrantyRegister.Entry>>();
        if(t.getWarrantyRegister()!=null)for(var e:t.getWarrantyRegister().entries()){
            result.add(new Term("M-"+e.key(),e.kind(),e.description(),e.months(),false,e.provider(),e.serial(),date(e.startDate()),date(e.endDate())));
            if(e.usedPartId()!=null)coverage.computeIfAbsent(e.usedPartId(),k->new ArrayList<>()).add(e);
        }
        for(var p:parts){
            var qty=p.getQuantityUsed();
            if(qty==null||qty.signum()<=0)continue;
            var covered=coverage.getOrDefault(p.getId(),List.of());
            if(covered.stream().anyMatch(e->e.serial()==null||e.serial().isBlank()))continue;
            var remaining=qty.subtract(BigDecimal.valueOf(covered.size()));
            if(remaining.signum()<=0)continue;
            var label=partName(p)+(covered.isEmpty()?"":" (kalan: "+remaining.stripTrailingZeros().toPlainString()+")");
            result.add(fallback("P-"+p.getId(),"PART",label,6,delivered(t)));
        }
        var plan=t.getQuotePlan();
        if(plan!=null)for(var line:plan.view()){
            if(line.used()==null||line.used()<=0)continue;
            var ref="Q-"+line.key();
            if(line.warrantyMonths()>0)
                result.add(new Term(ref,line.kind(),line.description(),line.warrantyMonths(),false,line.provider(),line.serials(),
                        date(line.startDate()),date(line.endDate())));
            else if("PART".equals(line.kind())||"LABOR".equals(line.kind()))
                result.add(fallback(ref,line.kind(),line.description(),"PART".equals(line.kind())?6:12,date(plan.deliveredOn())));
        }
        return result;
    }
    static List<Term> sale(RetailSale sale,boolean includeInstallationPartDefault,LocalDate installationDate){
        var result=new ArrayList<Term>();
        for(int i=0;i<sale.getLines().size();i++){
            var item=sale.getLines().get(i);var ref="S-"+i;
            if(item.getMonths()!=null&&item.getMonths()>0&&item.getWarrantyEnd()!=null)
                result.add(new Term(ref,item.getKind(),item.getLabel(),item.getMonths(),false,item.getProvider(),item.getSerial(),
                        sale.getSaleDate(),item.getWarrantyEnd()));
            else if(includeInstallationPartDefault && "PART".equals(item.getKind()))
                result.add(fallback(ref,"PART",item.getLabel(),6,installationDate));
        }
        return result;
    }
}
