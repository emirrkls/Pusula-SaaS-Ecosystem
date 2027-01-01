package com.pusula.backend.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SuperAdminActivityController {
    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");
    private final JdbcTemplate db;
    private final String sql;

    public SuperAdminActivityController(JdbcTemplate db) throws IOException {
        this.db = db;
        this.sql = new ClassPathResource("sql/admin-activity.sql").getContentAsString(StandardCharsets.UTF_8);
    }

    public record Activity(Instant createdAt, Instant lastLoginAt, Instant lastOperationAt, int activeDays30) {}
    public record Business(long companyId, Activity activity, long customers, long tickets, long monthlyTickets,
                           Integer customerLimit, Integer monthlyTicketLimit) {}
    public record Account(long companyId, long accountId, String role, Activity activity) {}
    public record Snapshot(Instant asOf, List<Business> companies, List<Account> accounts) {}

    @GetMapping("/api/superadmin/activity")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','SUPER_ADMIN_OPS','SUPER_ADMIN_READONLY') and hasAuthority('SUPERADMIN_READ_COMPANIES')")
    @Transactional(readOnly = true, timeout = 12)
    public ResponseEntity<Snapshot> activity() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(snapshot(Clock.systemDefaultZone()));
    }

    Snapshot snapshot(Clock clock) {
        Instant now = clock.instant();
        Instant start = now.atZone(ISTANBUL).toLocalDate().minusDays(29).atStartOfDay(ISTANBUL).toInstant();
        // Use the same month boundaries as FeatureService.getCurrentUsage.
        LocalDate month = now.atZone(clock.getZone()).toLocalDate().withDayOfMonth(1);
        List<Business> companies = new ArrayList<>();
        List<Account> accounts = new ArrayList<>();
        db.query(sql, (RowCallbackHandler) row -> {
            long companyId = row.getLong("company_id");
            Long userId = row.getObject("account_id", Long.class);
            Activity activity = new Activity(time(row, "registered_at"), time(row, "last_login"),
                    time(row, "last_operation"), row.getInt("active_days"));
            if (userId != null) {
                accounts.add(new Account(companyId, userId, row.getString("role"), activity));
            } else {
                companies.add(new Business(companyId, activity, row.getLong("customers"), row.getLong("tickets"),
                        row.getLong("monthly_tickets"), row.getObject("max_customers", Integer.class),
                        row.getObject("max_monthly_tickets", Integer.class)));
            }
        }, Timestamp.from(start), Timestamp.from(now),
                Timestamp.from(month.atStartOfDay(clock.getZone()).toInstant()),
                Timestamp.from(month.plusMonths(1).atStartOfDay(clock.getZone()).toInstant()));
        return new Snapshot(now, companies, accounts);
    }

    private static Instant time(ResultSet row, String key) throws SQLException {
        Timestamp value = row.getTimestamp(key);
        return value == null ? null : value.toInstant();
    }
}
