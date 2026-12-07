package com.pusula.backend.service;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.LoggerFactory;

@Component
public class MaintenanceReminderJob {
    private final MaintenanceLifecycle plans; private final MaintenanceOffice office;
    public MaintenanceReminderJob(MaintenanceLifecycle plans,MaintenanceOffice office){this.plans=plans;this.office=office;}
    @Scheduled(cron="0 */15 9-18 * * *",zone="${app.business.timezone:Europe/Istanbul}")
    public void deliver(){
        var day=plans.today();
        for(var r:plans.units.due(day,PageRequest.of(0,200))){
            try{office.notifyOffice((Long)r[0],(Long)r[1],day);}
            catch(RuntimeException ex){LoggerFactory.getLogger(getClass()).warn("Maintenance reminder deferred for equipment {}",r[1],ex);}
        }
    }
}
