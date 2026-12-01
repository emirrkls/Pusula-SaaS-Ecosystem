package com.pusula.backend.controller;
import com.pusula.backend.service.RetailSaleService;
import com.pusula.backend.annotation.RequiresFeature;
import com.pusula.backend.entity.User;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import lombok.RequiredArgsConstructor;
import java.util.*;
@RestController @RequestMapping("/api/retail-sales") @RequiredArgsConstructor
@PreAuthorize("hasAnyRole('COMPANY_ADMIN','SUPER_ADMIN')") @RequiresFeature("COMMERCIAL_DEVICES")
public class RetailSaleController {
    private final RetailSaleService service;
    @GetMapping("/catalog") public List<RetailSaleService.Product> catalog(@AuthenticationPrincipal User u){return service.catalog(u.getCompanyId());}
    @GetMapping("/customer/{id}") public List<RetailSaleService.Receipt> history(@AuthenticationPrincipal User u,@PathVariable Long id){return service.history(u.getCompanyId(),id);}
    @PutMapping("/{saleId}/lines/{position}/claims/{key}") public RetailSaleService.Claim claim(@AuthenticationPrincipal User u,@PathVariable Long saleId,@PathVariable int position,@PathVariable UUID key){return service.claim(u.getCompanyId(),saleId,position,key);}
    @PutMapping("/{key}") public RetailSaleService.Receipt sell(@AuthenticationPrincipal User u,@PathVariable UUID key,@RequestBody RetailSaleService.Order order){return service.sell(u.getCompanyId(),key,order);}
}
