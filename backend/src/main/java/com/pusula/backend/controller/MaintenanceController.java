package com.pusula.backend.controller;
import com.pusula.backend.annotation.RequiresFeature;
import com.pusula.backend.dto.ServiceTicketDTO;
import com.pusula.backend.entity.User;
import com.pusula.backend.service.MaintenanceOffice;
import com.pusula.backend.service.MaintenanceOffice.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/maintenance") @RequiresFeature("SERVICE_TICKETS")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN','SUPER_ADMIN')")
public class MaintenanceController {
    private final MaintenanceOffice office;
    public MaintenanceController(MaintenanceOffice office){this.office=office;}
    @GetMapping public List<Row> list(@AuthenticationPrincipal User u){return office.office(u.getCompanyId());}
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','SUPER_ADMIN','TECHNICIAN')")
    @GetMapping("/tickets/{id}/equipment") public List<Row> units(@AuthenticationPrincipal User u,@PathVariable Long id){return office.ticketUnits(u,id);}
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','SUPER_ADMIN','TECHNICIAN')")
    @PutMapping("/tickets/{id}/plan") public ServiceTicketDTO plan(@AuthenticationPrincipal User u,@PathVariable Long id,@RequestBody ServiceTicketDTO plan){return office.configure(u,id,plan);}
    @GetMapping("/customers/{id}/equipment") public List<Row> equipment(@AuthenticationPrincipal User u,@PathVariable Long id){return office.equipment(u.getCompanyId(),id);}
    @PostMapping("/plans") public Result manual(@AuthenticationPrincipal User u,@RequestBody Manual p){return office.manual(u.getCompanyId(),p);}
    @PostMapping("/{id}/postpone") public Result postpone(@AuthenticationPrincipal User u,@PathVariable Long id,@RequestBody Change c){return office.postpone(u.getCompanyId(),id,c);}
    @PostMapping("/{id}/book") public Result book(@AuthenticationPrincipal User u,@PathVariable Long id,@RequestBody Change c){return office.book(u.getCompanyId(),id,c);}
}
