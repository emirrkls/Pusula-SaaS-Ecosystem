package com.pusula.desktop.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SessionManagerTest {

    @Test
    void refreshChangesGatesWithoutChangingLoginOrCrossingCompanies() {
        SessionManager.setSession("test","a","COMPANY_ADMIN",7L,"CIRAK",Map.of());
        long original = SessionManager.getSupportRevision();
        var trial = new com.pusula.desktop.dto.AccessContext("PATRON", Map.of("FINANCE_MODULE",true),false,3,
                new com.pusula.desktop.dto.AccessContext.Trial("ACTIVE", "2027-01-08T12:00:00Z"));
        assertTrue(trial.active());
        assertFalse(trial.eligible());
        assertTrue(SessionManager.applyAccess(original,trial));
        assertTrue(SessionManager.hasFeature("FINANCE_MODULE"));
        assertEquals(original,SessionManager.getSupportRevision());
        var free = new com.pusula.desktop.dto.AccessContext("CIRAK", Map.of(),false,null,
                new com.pusula.desktop.dto.AccessContext.Trial("EXPIRED",null));
        assertFalse(free.eligible());
        assertTrue(SessionManager.applyAccess(original,free));
        assertFalse(SessionManager.hasFeature("FINANCE_MODULE"));
        SessionManager.setSession("other","b","COMPANY_ADMIN",8L,"CIRAK",Map.of());
        assertFalse(SessionManager.applyAccess(original,trial));
        assertEquals("CIRAK",SessionManager.getPlanType());
    }

    @AfterEach
    void cleanUp() {
        SessionManager.clearSession();
    }

    @Test
    void expiredSessionIsInvalidatedAndReportedOnlyOnce() {
        AtomicInteger callbacks = new AtomicInteger();
        SessionManager.setSession("token", "admin", "COMPANY_ADMIN", 10L, "PATRON", Map.of());
        SessionManager.setSessionExpiredHandler(callbacks::incrementAndGet);

        Runnable first = SessionManager.expireSession("token");
        Runnable second = SessionManager.expireSession("token");

        assertNotNull(first);
        assertNull(second);
        assertFalse(SessionManager.isLoggedIn());
        first.run();
        assertEquals(1, callbacks.get());
    }

    @Test
    void newLoginResetsExpirationGuard() {
        SessionManager.setSession("first", "admin", "COMPANY_ADMIN", 10L);
        SessionManager.setSessionExpiredHandler(() -> { });
        assertNotNull(SessionManager.expireSession("first"));

        SessionManager.setSession("second", "admin", "COMPANY_ADMIN", 10L);
        SessionManager.setSessionExpiredHandler(() -> { });

        assertNotNull(SessionManager.expireSession("second"));
    }

    @Test
    void delayedFailureFromOldTokenCannotInvalidateNewLogin() {
        SessionManager.setSession("old", "admin", "COMPANY_ADMIN", 10L);
        SessionManager.setSession("new", "admin", "COMPANY_ADMIN", 10L);
        SessionManager.setSessionExpiredHandler(() -> { });

        assertNull(SessionManager.expireSession("old"));
        assertTrue(SessionManager.isLoggedIn());
        assertEquals("new", SessionManager.getToken());
    }
}
