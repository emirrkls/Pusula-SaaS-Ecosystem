package com.pusula.desktop.util;

import java.util.Collections;
import java.util.Map;

public class SessionManager {
    private static volatile long supportRevision;
    public static long getSupportRevision() { return supportRevision; }
    private static volatile String authToken;
    private static volatile String username;
    private static volatile String userRole;
    private static volatile Long companyId;
    private static volatile String planType;
    private static volatile Map<String, Boolean> features = Collections.emptyMap();
    private static Runnable sessionExpiredHandler;
    private static boolean sessionExpirationHandled;

    public static void setSession(String token, String user, String role, Long cId) {
        setSession(token, user, role, cId, null, Collections.emptyMap());
    }

    public static synchronized void setSession(String token, String user, String role, Long cId,
            String plan, Map<String, Boolean> planFeatures) {
        supportRevision++;
        authToken = token;
        username = user;
        userRole = role;
        companyId = cId;
        planType = plan;
        features = planFeatures != null ? Map.copyOf(planFeatures) : Collections.emptyMap();
        sessionExpirationHandled = false;
    }

    public static Long getCompanyId() {
        return companyId;
    }

    public static String getAuthToken() {
        return authToken;
    }

    public static String getToken() {
        return authToken;
    }

    public static String getUsername() {
        return username;
    }

    public static String getUserRole() {
        return userRole;
    }

    public static synchronized boolean applyAccess(long revision, com.pusula.desktop.dto.AccessContext context) {
        if (authToken == null || supportRevision != revision || context == null
                || context.planType() == null || context.features() == null) return false;
        features = Map.copyOf(context.features());
        planType = context.planType();
        return true;
    }

    public static String getPlanType() {
        return planType;
    }

    public static boolean hasFeature(String featureKey) {
        return Boolean.TRUE.equals(features.get(featureKey));
    }

    public static synchronized void clearSession() {
        clearSessionState();
        sessionExpiredHandler = null;
        sessionExpirationHandled = false;
    }

    public static synchronized void setSessionExpiredHandler(Runnable handler) {
        sessionExpiredHandler = handler;
    }

    /**
     * Invalidates the current session once and returns the UI callback to invoke.
     * Concurrent API failures therefore cannot open multiple expiry dialogs.
     */
    public static synchronized Runnable expireSession(String rejectedToken) {
        if (sessionExpirationHandled || authToken == null || !authToken.equals(rejectedToken)) {
            return null;
        }
        sessionExpirationHandled = true;
        clearSessionState();
        Runnable handler = sessionExpiredHandler;
        sessionExpiredHandler = null;
        return handler;
    }

    private static void clearSessionState() {
        supportRevision++;
        authToken = null;
        username = null;
        userRole = null;
        companyId = null;
        planType = null;
        features = Collections.emptyMap();
    }

    public static boolean isLoggedIn() {
        return authToken != null;
    }

    public static boolean isAdmin() {
        return "COMPANY_ADMIN".equals(userRole) ||
                "SUPER_ADMIN".equals(userRole);
    }

    public static boolean isTechnician() {
        return "TECHNICIAN".equals(userRole);
    }
}
