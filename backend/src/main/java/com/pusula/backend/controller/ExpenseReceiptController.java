package com.pusula.backend.controller;

import com.pusula.backend.annotation.RequiresFeature;
import com.pusula.backend.dto.ReliableExpenseCreateRequest;
import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import com.pusula.backend.service.*;
import com.pusula.backend.support.SupportFiles;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/api/finance") @RequiredArgsConstructor
@RequiresFeature("FINANCE_MODULE") @PreAuthorize("hasAnyRole('COMPANY_ADMIN','SUPER_ADMIN')")
public class ExpenseReceiptController {
    private final FinanceService finance;
    private final ReliableMutationService reliable;
    private final ExpenseRepository expenses;
    private final FixedExpenseDefinitionRepository fixed;
    private final FeatureService features;
    private final JdbcTemplate jdbc;
    public record Submission(@NotNull @Valid ReliableExpenseCreateRequest expense, Long fixedExpenseId,
                             @Size(max=2796204) String image){}
    public record Photo(byte[] image){}
    @PostMapping("/expense-entries")
    public Expense create(@AuthenticationPrincipal User user,@RequestHeader("Idempotency-Key") String key,@Valid @RequestBody Submission in){
        Long company=user.getCompanyId();
        return reliable.execute(key,"expense.entry",in,()->{
            var expense=in.expense().toExpense(company);
            if(in.fixedExpenseId()!=null){
                fixed.findByIdAndCompanyId(in.fixedExpenseId(),company).orElseThrow(()->new IllegalArgumentException("Sabit gider bulunamadı."));
                expense.setFixedExpenseId(in.fixedExpenseId());
            }
            byte[] safe=in.image()==null?null:SupportFiles.sanitizeImage(Base64.getDecoder().decode(in.image()));
            if(safe!=null){
                // Serialize receipt quota checks; financial row, bytes and retry receipt commit together.
                jdbc.queryForObject("select id from companies where id=? for update",Long.class,company);
                features.checkStorageQuota(company,safe.length);expense.setReceiptBytes(safe.length);
            }
            var saved=finance.addExpense(expense);
            if(safe!=null)jdbc.update("insert into expense_receipts(expense_id,image_bytes) values (?,?)",saved.getId(),safe);
            return saved;
        },Expense::getId,id->expenses.findByIdAndCompanyId(id,company).orElse(null));
    }
    @GetMapping("/expenses/{id}/receipt")
    public ResponseEntity<Photo> read(@AuthenticationPrincipal User user,@PathVariable Long id){
        var found=jdbc.query("select r.image_bytes from expense_receipts r join expenses e on e.id=r.expense_id where e.company_id=? and e.id=?",
                (rs,n)->new Photo(rs.getBytes(1)),user.getCompanyId(),id);
        return found.isEmpty()?ResponseEntity.notFound().build():ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(found.get(0));
    }
}
