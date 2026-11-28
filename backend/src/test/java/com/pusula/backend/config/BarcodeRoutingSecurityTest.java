package com.pusula.backend.config;

import com.pusula.backend.controller.InventoryController;
import com.pusula.backend.entity.Inventory;
import com.pusula.backend.entity.User;
import com.pusula.backend.repository.InventoryRepository;
import com.pusula.backend.service.InventoryService;
import com.pusula.backend.service.JwtService;
import com.pusula.backend.service.UploadUrlSigner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Real embedded HTTP server: MockMvc alone does not exercise servlet ERROR dispatches. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        classes = BarcodeRoutingSecurityTest.ProbeConfiguration.class, properties = {
        "jwt.secret=local-only-test-secret-not-used-for-production-signing",
        "jwt.expiration=86400000", "spring.flyway.enabled=false",
        "spring.main.banner-mode=off", "logging.level.root=ERROR"
})
class BarcodeRoutingSecurityTest {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class, FlywayAutoConfiguration.class})
    @Import({SecurityConfig.class, JwtAuthenticationFilter.class, UploadSecurityFilter.class,
            GlobalExceptionHandler.class, InventoryController.class})
    static class ProbeConfiguration {}

    @LocalServerPort int port;
    @MockBean JwtService jwtService;
    @MockBean UserDetailsService userDetailsService;
    @MockBean AuthenticationProvider authenticationProvider;
    @MockBean UploadUrlSigner signer;
    @MockBean InventoryRepository repository;
    @MockBean InventoryService inventoryService;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void validTenantSession() {
        User user = new User();
        user.setCompanyId(16L);
        user.setRole("TECHNICIAN");
        when(jwtService.extractUsername("test-barcode-session")).thenReturn("barcode-probe");
        when(jwtService.isTokenValid(eq("test-barcode-session"), any(UserDetails.class))).thenReturn(true);
        when(userDetailsService.loadUserByUsername("barcode-probe")).thenReturn(user);
        when(repository.findByBarcodeNormalized(anyString(), eq(16L))).thenReturn(Optional.empty());
    }

    @Test
    void legacyQrPathRejectionIs400NotFalseSessionExpiryAndSessionStillWorks() throws Exception {
        var response = get("/api/inventory/barcode/http%3A//example.com/products/parts/item", true);
        assertEquals(400, response.statusCode(), response.body());
        assertTrue(response.body().contains("INVALID_REQUEST_PATH"));
        verifyNoInteractions(repository);
        assertEquals(404, get(query("UNKNOWN"), true).statusCode());
    }

    @Test
    void urlsAndReservedCharactersAreLiteralTenantScopedBarcodeValues() throws Exception {
        for (String code : new String[]{"https://example.com/p/1?a=b&c=+5#top", "part/+?%&#=", "Ürün İstanbul 01"}) {
            var response = get(query(code), true);
            assertEquals(404, response.statusCode(), response.body());
            verify(repository).findByBarcodeNormalized(code, 16L);
        }
    }

    @Test
    void zeroStockRemainsAProductAndTechnicianResponseNeverExposesCost() throws Exception {
        Inventory item = Inventory.builder().id(55L).companyId(16L).partName("Test part")
                .quantity(0).buyPrice(new java.math.BigDecimal("25")).sellPrice(new java.math.BigDecimal("35")).build();
        when(repository.findByBarcodeNormalized("123", 16L)).thenReturn(Optional.of(item));
        for (String path : new String[]{query("123"), "/api/inventory/barcode/123"}) {
            var response = get(path, true);
            assertEquals(200, response.statusCode(), response.body());
            assertTrue(response.body().contains("\"quantity\":0"));
            assertFalse(response.body().contains("buyPrice"));
        }
    }

    @Test
    void invalidAndMissingBarcodesNeverBecomeAuthenticationErrors() throws Exception {
        assertEquals(404, get(query("   "), true).statusCode());
        assertEquals(400, get(query("a".repeat(256)), true).statusCode());
        assertEquals(400, get(query("123\n456"), true).statusCode());
        assertEquals(400, get("/api/inventory/barcode", true).statusCode());
        verifyNoInteractions(repository);
    }

    @Test
    void unauthenticatedLookupStillRequiresLogin() throws Exception {
        var response = get(query("123"), false);
        assertEquals(401, response.statusCode());
        assertTrue(response.body().contains("AUTHENTICATION_REQUIRED"));
        verifyNoInteractions(repository);
    }

    private String query(String code) {
        return "/api/inventory/barcode?code=" + URLEncoder.encode(code, StandardCharsets.UTF_8);
    }

    private HttpResponse<String> get(String path, boolean authenticated) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (authenticated) request.header("Authorization", "Bearer test-barcode-session");
        return client.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
    }
}
