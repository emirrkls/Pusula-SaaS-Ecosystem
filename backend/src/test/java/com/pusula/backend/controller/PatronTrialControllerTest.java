package com.pusula.backend.controller;

import com.pusula.backend.entity.*;
import com.pusula.backend.repository.CompanyRepository;
import com.pusula.backend.service.*;
import java.time.*;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PatronTrialControllerTest {
    private final CompanyRepository repo = mock(CompanyRepository.class);
    private final FeatureService features = mock(FeatureService.class);
    private final AuditLogService audit = mock(AuditLogService.class);
    private final jakarta.persistence.EntityManager persistence = mock(jakarta.persistence.EntityManager.class);
    private final PatronTrialController api = new PatronTrialController(repo,features,audit,persistence);
    private final Company company = new Company();
    private final User actor = new User();

    @BeforeEach void setup() {
        company.setId(8L);
        CompanyAccessPolicy.initializeFreePlan(company);
        actor.setRole("COMPANY_ADMIN");
        actor.setCompanyId(8L);
        when(repo.lockById(8L)).thenReturn(Optional.of(company));
    }

    private int manage(String action, Integer days, Instant end) {
        return api.manage(8L,new PatronTrialController.Change(action,days,end,"Deneme testi",true)).getStatusCode().value();
    }

    @Test void idempotentAndCannotRestart() {
        actor.setRole("TECHNICIAN");
        assertEquals(403,api.start(actor).getStatusCode().value());
        verifyNoInteractions(repo);
        actor.setRole("COMPANY_ADMIN");
        assertEquals(200,api.start(actor).getStatusCode().value());
        Instant end = company.getPatronTrial().endsAt();
        assertEquals(200,api.start(actor).getStatusCode().value());
        assertEquals(409,manage("START",null,null));
        assertEquals(end,company.getPatronTrial().endsAt());
        verify(repo,times(1)).saveAndFlush(company);
        company.setPatronTrial(new PatronTrial(Instant.now().minus(Duration.ofDays(8)),false));
        assertEquals(409,api.start(actor).getStatusCode().value());
        assertEquals(409,manage("EXTEND",3,company.getPatronTrial().endsAt()));
    }

    @Test void adminChangesRespectExpiryAndAStalePage() {
        assertEquals(400,api.manage(8L,new PatronTrialController.Change("START",null,null,"no",false)).getStatusCode().value());
        assertEquals(200,manage("START",null,null));
        Instant end=company.getPatronTrial().endsAt();
        assertEquals("ADMIN",company.getPatronTrial().source());
        for(int days:new int[]{0,-1,31}) assertEquals(400,manage("EXTEND",days,end));
        assertEquals(200,manage("EXTEND",3,end));
        assertEquals(409,manage("EXTEND",3,end));
        assertEquals(409,manage("END",null,end));
        assertEquals(200,manage("END",null,end.plus(Duration.ofDays(3))));
        assertEquals(PlanType.CIRAK,CompanyAccessPolicy.effectivePlan(company));
        assertFalse(CompanyAccessPolicy.isReadOnly(company));
        assertEquals(409,manage("START",null,null));
    }

    @Test void preloadedCompanyIsRefreshedOnlyAfterLockAndCannotResetAnotherAdminsTrial() {
        var existing = new PatronTrial(Instant.now().minusSeconds(4000),true);
        doAnswer(invocation -> { company.setPatronTrial(existing); return null; }).when(persistence).refresh(company);
        assertEquals(200,api.start(actor).getStatusCode().value());
        var order = inOrder(repo,persistence);
        order.verify(repo).lockById(8L);
        order.verify(persistence).refresh(company);
        verify(repo,never()).saveAndFlush(any());
        assertSame(existing,company.getPatronTrial());
    }

    @Test void cannotOverwriteBillingOrSuspension() {
        company.setPlanType(PlanType.USTA);
        assertEquals(409,manage("START",null,null));
        company.setPlanType(PlanType.CIRAK);
        company.setSubscriptionStatus("SUSPENDED");
        assertEquals(409,api.start(actor).getStatusCode().value());
        company.setSubscriptionStatus("ACTIVE");
        company.setExternalSubscriptionId("existing");
        assertEquals(409,api.start(actor).getStatusCode().value());
        assertNull(company.getPatronTrial());
    }

    @Test void methodSecuritySeparatesRoles() {
        try(var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(CompanyRepository.class,()->repo);
            ctx.getBeanFactory().registerSingleton("auditLogService",audit);
            ctx.getBeanFactory().registerSingleton("entityManager",persistence);
            ctx.registerBean(FeatureService.class,()->features);
            ctx.register(SuperAdminActivityControllerTest.Security.class,PatronTrialController.class);
            ctx.refresh();
            var secured=ctx.getBean(PatronTrialController.class);
            for(String role : new String[]{"ROLE_TECHNICIAN","ROLE_SUPER_ADMIN_READONLY","ROLE_COMPANY_ADMIN","ROLE_SUPER_ADMIN"}) {
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("test",null,
                        AuthorityUtils.createAuthorityList(role)));
                assertThrows(AccessDeniedException.class,()->secured.manage(8L,null));
                if(!role.equals("ROLE_COMPANY_ADMIN")) assertThrows(AccessDeniedException.class,()->secured.start(actor));
            }
        } finally { SecurityContextHolder.clearContext(); }
    }
}
