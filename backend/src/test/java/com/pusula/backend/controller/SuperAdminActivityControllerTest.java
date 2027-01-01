package com.pusula.backend.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SuperAdminActivityControllerTest {
    @EnableMethodSecurity
    static class Security {}

    @Test
    void requiresBothAdministrativeRoleAndCompanyReadPermission() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            var db = mock(JdbcTemplate.class);
            ctx.registerBean(JdbcTemplate.class, () -> db);
            ctx.register(Security.class, SuperAdminActivityController.class);
            ctx.refresh();
            var controller = ctx.getBean(SuperAdminActivityController.class);
            clearInvocations(db); // Ignore the bean initialization callback, before any requests.
            for (String role : new String[]{"ROLE_COMPANY_ADMIN","ROLE_TECHNICIAN","SUPERADMIN_READ_COMPANIES","ROLE_SUPER_ADMIN"}) {
                login(role);
                assertThrows(AccessDeniedException.class, controller::activity);
            }
            verifyNoInteractions(db);
            for (String role : new String[]{"ROLE_SUPER_ADMIN","ROLE_SUPER_ADMIN_OPS","ROLE_SUPER_ADMIN_READONLY"}) {
                login(role, "SUPERADMIN_READ_COMPANIES");
                assertEquals("no-store",controller.activity().getHeaders().getCacheControl());
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void login(String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("test",null,AuthorityUtils.createAuthorityList(authorities)));
    }

    @Test
    @EnabledIfEnvironmentVariable(named="PUSULA_ACTIVITY_TEST_PASSWORD", matches=".+")
    void localPostgresCountsRecordsOnceAndNeverAttributesByTenantAlone() throws Exception {
        var ds = new SingleConnectionDataSource("jdbc:postgresql://127.0.0.1:54973/postgres","panel_test",
                System.getenv("PUSULA_ACTIVITY_TEST_PASSWORD"),true);
        try {
            var db = new JdbcTemplate(ds);
            db.execute("""
                    SET TIME ZONE 'America/New_York';
                    CREATE TEMP TABLE companies(id bigint, plan_type text, created_at timestamp, is_deleted boolean,
                        subscription_status text default 'ACTIVE', is_read_only boolean,
                        subscription_expires_at timestamp, subscription_provider text, external_subscription_id text,
                        iyzico_subscription_id text, app_store_transaction_hash text, trial_ends_at timestamp);
                    CREATE TEMP TABLE plans(name text, max_customers int, max_monthly_tickets int);
                    CREATE TEMP TABLE users(id bigint, company_id bigint, role text, created_at timestamp, is_deleted boolean);
                    CREATE TEMP TABLE audit_logs(company_id bigint,user_id bigint, timestamp timestamptz,
                         entity_type text,action_type text,is_deleted boolean default false);
                    CREATE TEMP TABLE customers(company_id bigint, created_at timestamp, is_deleted boolean default false);
                    CREATE TEMP TABLE service_tickets (LIKE customers INCLUDING DEFAULTS);
                    CREATE TEMP TABLE proposals (LIKE customers INCLUDING DEFAULTS);
                    CREATE TEMP TABLE inventory (LIKE customers INCLUDING DEFAULTS);
                    CREATE TEMP TABLE commercial_devices (LIKE customers INCLUDING DEFAULTS);
                    INSERT INTO companies VALUES (1,'USTA','2026-12-01',false),(2,'FREE','2026-12-02',false),
                         (3,'CIRAK','2026-12-01',true),(4,NULL,'2026-12-03',false);
                    INSERT INTO plans VALUES ('USTA',100,50),('CIRAK',20,-1);
                    INSERT INTO users VALUES (11,1,'COMPANY_ADMIN','2026-12-01',false),(12,1,'TECHNICIAN','2026-12-02',false),
                        (13,1,'SUPER_ADMIN','2026-12-03',false),(14,1,'TECHNICIAN','2026-12-04',true),
                        (21,2,'COMPANY_ADMIN','2026-12-02',false),(31,3,'COMPANY_ADMIN','2026-12-02',false);
                    INSERT INTO audit_logs VALUES (1,11,'2026-12-31 20:50+00','AUTH','LOGIN_SUCCESS'),
                        (1,12,'2026-12-31 20:59+00','TICKET','UPDATE'),(1,12,'2026-12-31 21:00+00','TICKET','NOTE'),
                        (1,12,'2026-12-31 21:30+00','TICKET','NOTE'),(1,11,'2027-01-02 08:00+00','AUTH','LOGIN_FAILED'),
                        (1,13,'2027-01-02 08:30+00','COMPANY','UPDATE'),(1,0,'2027-01-02 08:10+00','TICKET','UPDATE'),
                        (1,14,'2027-01-02 09:00+00','TICKET','CREATE'),(2,11,'2027-01-02 09:10+00','TICKET','UPDATE'),
                        (2,21,'2026-12-02 11:00+00','AUTH','USER_REGISTERED_APPLE'),
                        (2,21,'2026-12-02 11:00+00','AUTH','LOGIN_SUCCESS_APPLE');
                    INSERT INTO customers VALUES (1,'2026-12-02',false),(1,'2027-01-02 09:00',true),(3,'2026-12-22',false);
                    INSERT INTO service_tickets VALUES (1,'2026-12-31 23:59',false),(1,'2027-01-01 00:00',false),(1,'2027-01-02',true);
                    """);
            var migration = new org.springframework.core.io.ClassPathResource("db/migration/V59__patron_trial.sql");
            db.execute(migration.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
            var s = new SuperAdminActivityController(db).snapshot(
                    Clock.fixed(Instant.parse("2027-01-02T10:00:00Z"), ZoneOffset.UTC));
            assertEquals(3,s.companies().size());
            assertEquals(3,s.accounts().size());
            var first = s.companies().get(0);
            assertEquals(1,first.customers());
            assertEquals(2,first.tickets());
            assertEquals(1,first.monthlyTickets());
            assertEquals(50,first.monthlyTicketLimit());
            assertEquals(2,first.activity().activeDays30());
            assertEquals(Instant.parse("2027-01-01T00:00:00Z"),first.activity().lastOperationAt());
            assertEquals(Instant.parse("2026-12-31T20:50:00Z"),first.activity().lastLoginAt());
            assertEquals(0,s.accounts().get(0).activity().activeDays30());
            assertEquals(2,s.accounts().get(1).activity().activeDays30());
            assertNull(s.companies().get(1).activity().lastOperationAt());
            assertNotNull(s.companies().get(1).activity().lastLoginAt());
            assertNull(s.companies().get(1).customerLimit());
            assertEquals(-1,s.companies().get(2).monthlyTicketLimit());
            assertEquals(0,s.companies().get(2).tickets());
            assertEquals(0,db.queryForObject("SELECT count(*) FROM companies WHERE patron_started_at IS NOT NULL", Integer.class));
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                    db.update("UPDATE companies SET patron_started_at = now() WHERE id = 4"));
            db.execute("INSERT INTO plans VALUES ('PATRON',10000,2000)");
            db.execute("UPDATE companies SET patron_started_at=now(), patron_ends_at=now()+interval '7 days', patron_source='SELF' WHERE id=4");
            var live = new SuperAdminActivityController(db);
            assertEquals(2000,live.activity().getBody().companies().get(2).monthlyTicketLimit());
            db.execute("UPDATE companies SET subscription_status='SUSPENDED' WHERE id=4");
            assertEquals(-1,live.activity().getBody().companies().get(2).monthlyTicketLimit());
            db.execute("UPDATE companies SET subscription_status='ACTIVE', patron_started_at=now()-interval '8 days', patron_ends_at=now()-interval '1 day' WHERE id=4");
            assertEquals(-1,live.activity().getBody().companies().get(2).monthlyTicketLimit());
            assertEquals(2,live.activity().getBody().companies().get(0).tickets());
        } finally {
            ds.destroy();
        }
    }
}
