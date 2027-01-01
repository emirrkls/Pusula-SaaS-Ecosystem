package com.pusula.desktop.api;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.*;
public interface MaintenanceApi {
    record Unit(Long id,long revision,Long customerId,String customerName,String customerPhone,String label,String dueDate,Long sourceTicketId,Long bookedTicketId,String status,String notifyOn){
        public Unit(Long id, long revision, Long customerId, String customerName, String customerPhone,
                    String label, String dueDate, Long sourceTicketId, Long bookedTicketId, String status) {
            this(id, revision, customerId, customerName, customerPhone, label, dueDate, sourceTicketId, bookedTicketId, status, null);
        }
        public String toString(){return label;}
        public String display(){return customerName+" · "+label+" · "+dueDate+" · "+(bookedTicketId!=null?"Randevulu #"+bookedTicketId:"OVERDUE".equals(status)?"Gecikmiş":"UPCOMING".equals(status)?"Aranacak":"Planlandı");}
    }
    record Plan(String jobType,Long equipmentId,String newEquipmentLabel,String nextMaintenanceDate,Integer maintenanceLeadDays){}
    record Manual(Long customerId,Long equipmentId,String label,String date,int leadDays){}
    @GET("api/maintenance/customers/{id}/equipment") Call<List<Unit>> customerUnits(@Path("id") Long id);
    @POST("api/maintenance/plans") Call<Result> manual(@Body Manual p);
    record Change(long revision,Long sourceTicketId,String date,String appointment){}
    record Result(Long id){}
    @GET("api/maintenance") Call<List<Unit>> office();
    @GET("api/maintenance/tickets/{id}/equipment") Call<List<Unit>> units(@Path("id") Long ticket);
    @PUT("api/maintenance/tickets/{id}/plan") Call<com.pusula.desktop.dto.ServiceTicketDTO> save(@Path("id") Long id,@Body Plan plan);
    @POST("api/maintenance/{id}/{action}") Call<Result> change(@Path("id") Long id,@Path("action") String action,@Body Change change);
}
