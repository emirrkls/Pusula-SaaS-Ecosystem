package com.pusula.desktop.api;
import java.math.BigDecimal;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.*;

public interface RetailApi {
    record Product(String kind,Long id,String label,BigDecimal price,BigDecimal stock){public String toString(){return label+" · "+price+" TL";}}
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
