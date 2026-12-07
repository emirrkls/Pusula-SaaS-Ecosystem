package com.pusula.desktop.controller;
import com.google.gson.Gson;
import com.pusula.desktop.api.MaintenanceApi;
import com.pusula.desktop.dto.ServiceTicketDTO;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class MaintenanceWireTest {
    @Test void workTypesAndEligibility(){
        assertEquals(5,MaintenanceDialog.Job.values().length);
        for(var j:MaintenanceDialog.Job.values()){
            assertEquals(j==MaintenanceDialog.Job.INSTALLATION||j==MaintenanceDialog.Job.MAINTENANCE,j.eligible());
            var t=new ServiceTicketDTO();t.setJobType(j.name());assertEquals(j.name(),t.getJobType());
        }
    }
    @Test void postponementIsNotAnAppointment(){
        var c=new MaintenanceApi.Change(2,31L,"2027-02-01",null);
        var json=new Gson().toJsonTree(c).getAsJsonObject();
        assertFalse(json.has("appointment"));assertEquals(31,json.get("sourceTicketId").getAsInt());
    }
}
