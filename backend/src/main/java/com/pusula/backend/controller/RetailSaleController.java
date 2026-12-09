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
@PreAuthorize("hasAnyRole('COMPANY_ADMIN','SUPER_ADMIN','TECHNICIAN')") @RequiresFeature("COMMERCIAL_DEVICES")
public class RetailSaleController {
    private final RetailSaleService service;
    @GetMapping("/catalog") public List<RetailSaleService.Product> catalog(@AuthenticationPrincipal User u){return service.catalog(u.getCompanyId(),"TECHNICIAN".equals(u.getRole()));}
    @GetMapping("/customers") public List<RetailSaleService.Buyer> buyers(@AuthenticationPrincipal User u){return service.buyers(u.getCompanyId());}
    @GetMapping("/customer/{id}") public List<RetailSaleService.Receipt> history(@AuthenticationPrincipal User u,@PathVariable Long id){return "TECHNICIAN".equals(u.getRole())?service.sellerHistory(u.getCompanyId(),u.getId(),id):service.history(u.getCompanyId(),id);}
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','SUPER_ADMIN')")
    @PutMapping("/{saleId}/lines/{position}/claims/{key}") public RetailSaleService.Claim claim(@AuthenticationPrincipal User u,@PathVariable Long saleId,@PathVariable int position,@PathVariable UUID key){return service.claim(u.getCompanyId(),saleId,position,key);}
    @PutMapping("/{key}") public RetailSaleService.Receipt sell(@AuthenticationPrincipal User u,@PathVariable UUID key,@RequestBody RetailSaleService.Order order){return service.sell(u,key,order);}
}
