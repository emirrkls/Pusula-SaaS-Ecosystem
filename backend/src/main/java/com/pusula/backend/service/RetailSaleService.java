package com.pusula.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;

@Service @RequiredArgsConstructor
public class RetailSaleService {
    public record Line(String kind, Long productId, BigDecimal quantity, BigDecimal expectedUnitPrice, String serial, int months, String provider, BigDecimal negotiatedPrice){
        public Line(String kind,Long productId,BigDecimal quantity,BigDecimal expectedUnitPrice,String serial,int months,String provider){
            this(kind,productId,quantity,expectedUnitPrice,serial,months,provider,null);
        }
    }
    public record Order(Long customerId, PaymentMethod payment, boolean install, List<Line> lines, LocalDate saleDate){
        public Order(Long customerId,PaymentMethod payment,boolean install,List<Line> lines){this(customerId,payment,install,lines,null);}
    }
    public record Product(String kind, Long id, String label, BigDecimal price, BigDecimal stock,
            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
            FxPrice sellingFx){
        public Product(String kind, Long id, String label, BigDecimal price, BigDecimal stock) {
            this(kind, id, label, price, stock, null);
        }
    }
    public record Receipt(Long id, UUID requestKey, LocalDate saleDate, BigDecimal total, PaymentMethod payment, Long installationTicketId,List<RetailSale.Item> lines){}
    private final EntityManager em;
    private final RetailSaleRepository sales;
    private final CommercialDeviceRepository devices;
    private final InventoryRepository parts;
    private final CustomerRepository customers;
    private final ServiceTicketRepository tickets;
    private final ExpenseRepository expenses;
    private final CurrentAccountRepository accounts;
    private final CurrentAccountLedgerService ledger;
    private final AccountPartyService parties;
    private final FeatureService features;
    private static final ObjectMapper JSON=new ObjectMapper().findAndRegisterModules();

    @Transactional(readOnly=true)
    public List<Product> catalog(Long company){
        return catalog(company,false);
    }
    @Transactional(readOnly=true) public List<Product> catalog(Long company,boolean partsOnly){
        var out=new ArrayList<Product>();
        if(!partsOnly) for(var d:devices.findByCompanyId(company)) if(d.getSellingPrice()!=null && d.getQuantity()!=null && d.getQuantity()>0)
            out.add(new Product("DEVICE",d.getId(),d.getBrand()+" "+d.getModel(),d.getSellingPrice(),BigDecimal.valueOf(d.getQuantity()),d.getSellingFx()));
        for(var p:parts.findByCompanyId(company)) if(p.getSellPrice()!=null && p.getQuantity()!=null && p.getQuantity().signum()>0)
            out.add(new Product("PART",p.getId(),p.getPartName(),p.getSellPrice(),p.getQuantity(),null));
        out.sort(Comparator.comparing(Product::label)); return out;
    }
    public record Buyer(Long id,String name){}
    @Transactional(readOnly=true) public List<Buyer> buyers(Long company){
        return em.createQuery("select new com.pusula.backend.service.RetailSaleService$Buyer(c.id,c.name) from Customer c where c.companyId=:company order by c.name,c.id",Buyer.class)
                .setParameter("company",company).getResultList();
    }
    @Transactional(readOnly=true) public List<Receipt> sellerHistory(Long company,Long user,Long customer){
        return sales.findByCompanyIdAndSellerIdAndCustomerIdOrderByIdDesc(company,Objects.requireNonNull(user),customer).stream().map(this::view).toList();
    }
    private Receipt view(RetailSale s){return new Receipt(s.getId(),s.getRequestKey(),s.getSaleDate(),s.getTotal(),s.getPayment(),s.getInstallationTicketId(),List.copyOf(s.getLines()));}
    @Transactional(readOnly=true)
    public List<Receipt> history(Long company,Long customer){
        return sales.findByCompanyIdAndCustomerIdOrderByIdDesc(company,customer).stream().map(this::view).toList();
    }
    public record Claim(Long ticketId){}
    @Transactional public Claim claim(Long company,Long saleId,int position,UUID key){
        var s=sales.forClaim(saleId,company).orElseThrow(()->new IllegalArgumentException("Satış bulunamadı."));
        check(position>=0 && position<s.getLines().size(),"Satış kalemi bulunamadı.");
        var line=s.getLines().get(position);String ref="S-"+saleId+"-"+position;
        var replay=tickets.findByCompanyIdAndWarrantyRequestKey(company,key.toString());
        if(replay.isPresent()){if(!ref.equals(replay.get().getWarrantyClaimRef()))throw new IllegalStateException("İşlem anahtarı başka bir kayda ait.");return new Claim(replay.get().getId());}
        var open=tickets.findByCompanyIdAndParentTicketIdAndWarrantyClaimRef(company,s.getInstallationTicketId(),ref).stream()
            .filter(t->t.getStatus()!=ServiceTicket.TicketStatus.COMPLETED && t.getStatus()!=ServiceTicket.TicketStatus.CANCELLED).findFirst();
        if(open.isPresent())return new Claim(open.get().getId());
        check(line.isWarrantyActive(),"Bu satış kaleminde aktif garanti yok.");features.checkQuota(company,"TICKETS");
        var t=new ServiceTicket();t.setCompanyId(company);t.setCustomerId(s.getCustomerId());t.setParentTicketId(s.getInstallationTicketId());
        t.setWarrantyClaimRef(ref);t.setWarrantyRequestKey(key.toString());t.setWarrantyCall(true);
        t.setDescription("Garanti servisi · "+line.getLabel()+(line.getSerial().isBlank()?"":" · "+line.getSerial())+" · Satış #"+saleId);
        t.setStatus(ServiceTicket.TicketStatus.PENDING);t.setCollectedAmount(BigDecimal.ZERO);t.setScheduledDate(LocalDateTime.now(ZoneId.of("Europe/Istanbul")));
        Long id=tickets.save(t).getId();features.incrementUsage(company,"TICKETS");return new Claim(id);
    }
    private static void check(boolean ok,String reason){if(!ok)throw new IllegalArgumentException(reason);}
    private static BigDecimal money(BigDecimal n){return n.setScale(2,RoundingMode.HALF_UP);}
    private static String fingerprint(Order o) {
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(JSON.writeValueAsString(o).getBytes(StandardCharsets.UTF_8)));}
        catch(Exception e){throw new IllegalStateException(e);}
    }

    @Transactional
    public Receipt sell(Long company,UUID key,Order o) {
        return process(company,null,false,key,o);
    }
    @Transactional public Receipt sell(User actor,UUID key,Order o){
        boolean tech="TECHNICIAN".equals(actor.getRole());
        if(tech && (o==null || o.install() || o.lines()==null || o.lines().stream().anyMatch(l->l==null || !"PART".equals(l.kind()) || l.negotiatedPrice()!=null)))
            throw new org.springframework.security.access.AccessDeniedException("Teknisyen yalnız katalog fiyatıyla yedek parça satabilir.");
        return process(actor.getCompanyId(),Objects.requireNonNull(actor.getId()),tech,key,o);
    }
    private Receipt process(Long company,Long seller,boolean tech,UUID key,Order o){
        check(key!=null && o!=null && o.customerId()!=null && o.payment()!=null && o.payment()!=PaymentMethod.WARRANTY,"Müşteri ve ödeme yöntemi seçin.");
        check(o.lines()!=null && !o.lines().isEmpty() && o.lines().size()<=100,"Sepette 1–100 kalem olmalı.");
        // Serialize receipt creation within the tenant, including the first request for a key.
        check(em.find(Company.class,company,LockModeType.PESSIMISTIC_WRITE)!=null,"İşletme bulunamadı.");
        String hash=fingerprint(o);var prior=sales.findByCompanyIdAndRequestKey(company,key);
        if(prior.isPresent()){if(tech&&!Objects.equals(prior.get().getSellerId(),seller))throw new org.springframework.security.access.AccessDeniedException("İşlem başka kullanıcıya ait.");if(!prior.get().getFingerprint().equals(hash))throw new IllegalStateException("Bu işlem anahtarı başka bir sepet için kullanılmış.");return view(prior.get());}
        var customer=customers.findByIdAndCompanyId(o.customerId(),company).orElseThrow(()->new IllegalArgumentException("Müşteri bulunamadı."));
        if(o.install()) features.checkQuota(company,"TICKETS");
        LocalDate today=LocalDate.now(ZoneId.of("Europe/Istanbul"));
        LocalDate date=Objects.requireNonNullElse(o.saleDate(),today);
        check(!date.isAfter(today),"Satış tarihi gelecekte olamaz.");
        var sale=new RetailSale();sale.setCompanyId(company);sale.setCustomerId(customer.getId());sale.setRequestKey(key);
        sale.setSellerId(seller);sale.setFingerprint(hash);sale.setPayment(o.payment());sale.setSaleDate(date);
        BigDecimal total=BigDecimal.ZERO,cost=BigDecimal.ZERO;
        var lines=new ArrayList<>(o.lines());check(lines.stream().allMatch(l->l!=null && l.kind()!=null && l.productId()!=null),"Geçersiz satış kalemi.");
        // Same catalog lock order as quote reservation. Duplicate SKUs see the managed stock after each line.
        lines.sort(Comparator.comparing(Line::kind).thenComparing(Line::productId));
        Set<String> serials=new HashSet<>();
        for(var l:lines){
            BigDecimal qty=l.quantity();check(qty!=null && qty.signum()>0 && qty.compareTo(BigDecimal.valueOf(1000000))<=0 && qty.stripTrailingZeros().scale()<=3,"Miktar geçersiz.");
            String serial=Objects.toString(l.serial(),"").strip();check(serial.length()<=128 && (serial.isEmpty() || qty.compareTo(BigDecimal.ONE)==0 && serials.add(serial.toLowerCase(Locale.ROOT))),"Serili ürünleri ayrı satırlarda ve benzersiz seriyle girin.");
            check(l.months()>=0 && l.months()<=600 && (l.months()==0 || Set.of("SERVICE","MANUFACTURER").contains(Objects.toString(l.provider(),""))),"Garanti bilgisi geçersiz.");
            String label;BigDecimal price,buy;
            if("DEVICE".equals(l.kind())){
                check(qty.stripTrailingZeros().scale()<=0,"Cihaz adedi tam sayı olmalı.");
                var d=devices.findByIdAndCompanyIdForUpdate(l.productId(),company).orElseThrow(()->new IllegalArgumentException("Cihaz bulunamadı."));
                check(d.getQuantity()!=null && d.getQuantity()>=qty.intValueExact(),"Cihaz stoğu yetersiz.");d.setQuantity(d.getQuantity()-qty.intValueExact());
                label=d.getBrand()+" "+d.getModel();price=d.getSellingPrice();buy=d.getBuyingPrice();
            }else{
                check("PART".equals(l.kind()),"Tür geçersiz.");
                var p=parts.findByIdAndCompanyIdForUpdate(l.productId(),company).orElseThrow(()->new IllegalArgumentException("Parça bulunamadı."));
                check(p.getQuantity()!=null && p.getQuantity().compareTo(qty)>=0,"Parça stoğu yetersiz.");p.setQuantity(p.getQuantity().subtract(qty));
                label=p.getPartName();price=p.getSellPrice();buy=p.getBuyPrice();
            }
            check(price!=null && price.signum()>=0,"Katalog fiyatı eksik.");
            check(l.expectedUnitPrice()!=null && money(price).compareTo(l.expectedUnitPrice())==0,"Satış fiyatı değişti. Kataloğu yenileyin.");
            if(l.negotiatedPrice()!=null){check(l.negotiatedPrice().signum()>=0 && l.negotiatedPrice().stripTrailingZeros().scale()<=2,"Satış fiyatı geçersiz.");price=l.negotiatedPrice();}
            var item=new RetailSale.Item();item.setKind(l.kind());item.setProductId(l.productId());item.setLabel(label);
            item.setQuantity(qty);item.setUnitPrice(money(price));item.setSerial(serial);item.setMonths(l.months());
            if(l.months()>0){item.setProvider(l.provider());item.setWarrantyEnd(date.plusMonths(l.months()));}
            sale.getLines().add(item);total=total.add(money(item.getUnitPrice().multiply(qty)));
            cost=cost.add(money(Objects.requireNonNullElse(buy,BigDecimal.ZERO).multiply(qty)));
        }
        check(total.signum()>0,"Satış toplamı sıfır olamaz.");sale.setTotal(total);
        sales.saveAndFlush(sale);
        String ref="Satış #"+sale.getId();
        if(o.install()){
            var t=new ServiceTicket();t.setJobType(com.pusula.backend.entity.JobType.INSTALLATION);t.setCompanyId(company);t.setCustomerId(customer.getId());t.setStatus(ServiceTicket.TicketStatus.PENDING);
            t.setDescription(ref+" · Montaj (ürün bedeli satışta işlendi)\n"+String.join("\n",sale.getLines().stream().map(l->l.getLabel()+" × "+l.getQuantity().stripTrailingZeros().toPlainString()+(l.getSerial().isBlank()?"":" · "+l.getSerial())).toList()));
            t.setCollectedAmount(BigDecimal.ZERO);t.setScheduledDate(date.atStartOfDay());
            sale.setInstallationTicketId(tickets.save(t).getId());features.incrementUsage(company,"TICKETS");
        }
        expenses.save(Expense.builder().companyId(company).customerId(customer.getId()).date(date).amount(total.negate())
            .category(ExpenseCategory.DEVICE_SALE).financialTreatment(ExpenseTreatment.CASH_ONLY).paymentMethod(o.payment())
            .sourceType("RETAIL_SALE").sourceId(sale.getId()).description(ref+" · Cihaz/parça satışı").build());
        if(cost.signum()>0)expenses.save(Expense.builder().companyId(company).customerId(customer.getId()).date(date).amount(cost)
            .category(ExpenseCategory.MATERIAL).financialTreatment(ExpenseTreatment.SERVICE_DIRECT_EXPENSE).paymentMethod(o.payment())
            .sourceType("RETAIL_SALE_COST").sourceId(sale.getId()).description(ref+" · Mal maliyeti").build());
        if(o.payment()==PaymentMethod.CURRENT_ACCOUNT){
            var account=accounts.findByCustomerIdAndCompanyIdForUpdate(customer.getId(),company).orElseGet(()->CurrentAccount.builder()
                .companyId(company).customer(customer).party(parties.ensureCustomerParty(customer)).balance(BigDecimal.ZERO).build());
            account.setBalance(account.getBalance().add(total));accounts.save(account);
            ledger.record(account,CurrentAccountTransaction.TransactionType.CHARGE,total,date,ref,o.payment(),"RETAIL_SALE",sale.getId());
        }
        return view(sale);
    }
}
