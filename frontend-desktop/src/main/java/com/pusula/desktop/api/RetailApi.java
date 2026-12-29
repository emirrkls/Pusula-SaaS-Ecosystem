package com.pusula.desktop.api;
import java.math.BigDecimal;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.*;

public interface RetailApi {
    record WarrantyRow(String id,String source,Long sourceId,String kind,String label,int months,boolean defaultTerm,String serial,String provider,String start,String end,String status){
        public String display(){return label+" · "+months+" ay"+(defaultTerm?" (varsayılan)":"")+" · "+stateLabel(status)
            +" · "+("SALE".equals(source)?"Satış #":"Servis fişi #")+sourceId
            +(end==null?"":" · "+start+" → "+end)+(serial==null||serial.isBlank()?"":" · Seri: "+serial);}
        public static String stateLabel(String status){return switch(status){case "ACTIVE"->"Aktif";case "EXPIRING"->"30 gün içinde bitiyor";case "EXPIRED"->"Süresi doldu";case "PENDING"->"Henüz başlamadı";default->"Tarih belirsiz";};}
    }
    @GET("api/customers/{id}/warranties") Call<List<WarrantyRow>> warranties(@Path("id") Long id);
    record Product(String kind,Long id,String label,BigDecimal price,BigDecimal stock,com.pusula.desktop.dto.FxPrice sellingFx){
        public Product(String kind,Long id,String label,BigDecimal price,BigDecimal stock){this(kind,id,label,price,stock,null);}
        public boolean matches(String type,String query){var tr=java.util.Locale.forLanguageTag("tr");return kind.equals(type)&&label.toLowerCase(tr).contains(query.strip().toLowerCase(tr));}
        public String toString(){return label+" · "+(sellingFx==null?"":sellingFx.display(1)+" / ")+price+" TL";}
    }
    record Line(String kind,Long productId,BigDecimal quantity,BigDecimal expectedUnitPrice,String serial,int months,String provider,BigDecimal negotiatedPrice){
        public Line(String kind,Long productId,BigDecimal quantity,BigDecimal expectedUnitPrice,String serial,int months,String provider){this(kind,productId,quantity,expectedUnitPrice,serial,months,provider,null);}
    }
    record Order(Long customerId,String payment,boolean install,List<Line> lines,String saleDate){
        public Order(Long id,String payment,boolean install,List<Line> lines){this(id,payment,install,lines,null);}
    }
    record Claim(Long ticketId){}
    record Sold(boolean warrantyActive,String label,BigDecimal quantity,String serial,String provider,String warrantyEnd){}
    record Receipt(Long id,String requestKey,String saleDate,BigDecimal total,Long installationTicketId,List<Sold> lines){}
    @PUT("api/retail-sales/{id}/lines/{n}/claims/{key}") Call<Claim> claim(@Path("id") Long id,@Path("n") int n,@Path("key") String key);
    @GET("api/retail-sales/catalog") Call<List<Product>> catalog();
    @GET("api/retail-sales/customer/{id}") Call<List<Receipt>> history(@Path("id") Long id);
    @PUT("api/retail-sales/{key}") Call<Receipt> sell(@Path("key") String key,@Body Order order);
}
