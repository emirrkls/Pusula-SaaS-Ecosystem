package com.pusula.backend.controller;

import com.pusula.backend.entity.Company;
import com.pusula.backend.entity.PatronTrial;
import com.pusula.backend.entity.User;
import com.pusula.backend.repository.CompanyRepository;
import com.pusula.backend.service.AuditLogService;
import com.pusula.backend.service.FeatureService;
import com.pusula.backend.service.PatronTrialPolicy;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;

@RestController
public class PatronTrialController {
    private final CompanyRepository companies;
    private final FeatureService features;
    private final AuditLogService audit;
    private final jakarta.persistence.EntityManager persistence;

    public PatronTrialController(CompanyRepository companies, FeatureService features, AuditLogService audit,
                                 jakarta.persistence.EntityManager persistence) {
        this.companies = companies;
        this.features = features;
        this.audit = audit;
        this.persistence = persistence;
    }

    private Company locked(Long id) {
        Company company = companies.lockById(id).orElse(null);
        // TenantInterceptor can load the entity before this transaction. Re-read after
        // acquiring the row lock, including when a concurrent request just committed.
        if (company != null) persistence.refresh(company);
        return company;
    }

    @PostMapping("/api/subscription/patron-trial")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    @Transactional
    public ResponseEntity<?> start(@AuthenticationPrincipal User actor) {
        if (actor == null || actor.getCompanyId() == null || !"COMPANY_ADMIN".equals(actor.getRole()))
            return ResponseEntity.status(403).build();
        Company company = locked(actor.getCompanyId());
        if (company == null) return ResponseEntity.notFound().build();
        Instant now = Instant.now();
        String state = PatronTrialPolicy.describe(company, now).state();
        // A retry after a lost response can only read the current end date.
        if ("ELIGIBLE".equals(state)) {
            company.setPatronTrial(new PatronTrial(now, false));
            companies.saveAndFlush(company);
            audit.log("PATRON_TRIAL_START", "COMPANY", company.getId(), "7 günlük Patron denemesi başlatıldı.");
        } else if (!"ACTIVE".equals(state)) return conflict();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(features.getFeatureContext(company.getId()));
    }

    public record Change(String action, Integer days, Instant expectedEnd, String reason, Boolean confirmAction) {}

    @PostMapping("/api/superadmin/companies/{id}/patron-trial")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','SUPER_ADMIN_OPS') and hasAuthority('SUPERADMIN_WRITE_COMPANY')")
    @Transactional
    public ResponseEntity<?> manage(@PathVariable Long id, @RequestBody Change change) {
        if (!Boolean.TRUE.equals(change.confirmAction()) || change.reason() == null || change.reason().strip().length() < 5
                || change.reason().length() > 250 || change.action() == null)
            return invalid();
        Company company = locked(id);
        if (company == null) return ResponseEntity.notFound().build();
        Instant now = Instant.now();
        var before = PatronTrialPolicy.describe(company, now);
        switch (change.action()) {
            case "START" -> {
                if (change.days() != null || change.expectedEnd() != null) return invalid();
                if (!"ELIGIBLE".equals(before.state())) return conflict();
                company.setPatronTrial(new PatronTrial(now, true));
            }
            case "EXTEND", "END" -> {
                if (!"ACTIVE".equals(before.state()) || !before.endsAt().equals(change.expectedEnd())) return conflict();
                if ("END".equals(change.action())) {
                    if (change.days() != null) return invalid();
                    company.getPatronTrial().close(now);
                } else {
                    if (change.days() == null || change.days() < 1 || change.days() > 30) return invalid();
                    company.getPatronTrial().extend(change.days());
                }
            }
            default -> { return invalid(); }
        }
        companies.saveAndFlush(company);
        var after = PatronTrialPolicy.describe(company, now);
        audit.logChange("PATRON_TRIAL_" + change.action(), "COMPANY", id, change.reason().strip(), before, after);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(after);
    }

    private ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest().body(Map.of("message", "İşlemi, onayı, gün sayısını ve gerekçeyi kontrol edin."));
    }

    private ResponseEntity<?> conflict() {
        return ResponseEntity.status(409).body(Map.of("message", "Deneme durumu değişti veya bu işletme uygun değil. Listeyi yenileyin."));
    }
}
