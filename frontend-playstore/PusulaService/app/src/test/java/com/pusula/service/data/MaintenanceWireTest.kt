package com.pusula.service.data
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.pusula.service.data.model.*
import org.junit.Assert.*
import org.junit.Test

class MaintenanceWireTest {
    private val gson=Gson()
    @Test fun legacyTicketHasNoInventedMaintenance(){val t=gson.fromJson("""{"id":42,"status":"COMPLETED"}""",FieldTicketDTO::class.java)
        assertNull(t.equipmentId);assertNull(t.nextMaintenanceDate);assertNull(t.jobType)}
    @Test fun clearingAndPostponingDoNotCreateAnAppointment(){
        val plan=gson.toJsonTree(MaintPlan("MAINTENANCE",10,null,null,null)).asJsonObject
        assertFalse(plan.has("nextMaintenanceDate"));assertEquals(10,plan["equipmentId"].asInt)
        val later=gson.toJsonTree(MaintChange(2,42,"2027-05-05",null)).asJsonObject
        assertFalse(later.has("appointment"));assertEquals(42,later["sourceTicketId"].asInt)}
    @Test fun allJobTypesReachTheTicketRequest(){for(kind in listOf("INSTALLATION","MAINTENANCE","REPAIR","SURVEY","OTHER")){
        val d=gson.toJsonTree(CreateTicketRequest(4,"Test",jobType=kind)).asJsonObject
        assertEquals(kind,d["jobType"].asString)}}
}
