package com.pusula.backend.controller;
import com.pusula.backend.annotation.RequiresFeature;
import com.pusula.backend.entity.User;
import com.pusula.backend.service.CustomerWarrantyTracker;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor @RequestMapping("/api/customers")
@RequiresFeature("CUSTOMER_MANAGEMENT") @PreAuthorize("hasAnyRole('COMPANY_ADMIN','SUPER_ADMIN')")
public class CustomerWarrantyController {
    private final CustomerWarrantyTracker tracker;
    @GetMapping("/{id}/warranties")
    public List<CustomerWarrantyTracker.Row> list(@AuthenticationPrincipal User user,@PathVariable Long id){
        return tracker.list(user.getCompanyId(),id);
    }
}
