package com.pusula.backend.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final AuthenticationProvider authenticationProvider;
    private final UploadSecurityFilter uploadSecurityFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthFilter, AuthenticationProvider authenticationProvider,
            UploadSecurityFilter uploadSecurityFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.authenticationProvider = authenticationProvider;
        this.uploadSecurityFilter = uploadSecurityFilter;
    }

    @Bean
    public WebSecurityCustomizer rejectedRequestResponse() {
        // Keep StrictHttpFirewall protections. Write the rejection directly: sendError
        // dispatches to the authenticated /error route and can turn a bad path into 401,
        // making mobile clients discard an otherwise valid session.
        return web -> web.requestRejectedHandler((request, response, exception) -> writeSecurityError(
                response, HttpServletResponse.SC_BAD_REQUEST, "INVALID_REQUEST_PATH",
                "İstek adresi geçersiz. Lütfen işlemi yeniden deneyin."));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/authenticate", "/api/auth/register-individual", "/api/auth/google",
                                "/api/auth/apple", "/api/auth/apple/challenge",
                                "/api/public/**", "/api/subscription/plans", "/api/payment/webhook/**",
                                "/h2-console/**", "/uploads/**", "/downloads/**").permitAll()
                        .requestMatchers("/api/auth/register").hasAnyRole("COMPANY_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/finance/**").hasAnyRole("COMPANY_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/settings/**").hasAnyRole("COMPANY_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/notifications/**").hasAnyRole("COMPANY_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/service-network/**").hasAnyRole("COMPANY_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/push-devices/**").hasAnyRole("COMPANY_ADMIN", "SUPER_ADMIN", "TECHNICIAN")
                        .requestMatchers("/api/tickets/bulk-assign").hasAnyRole("COMPANY_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/tickets/*/reopen").hasAnyRole("COMPANY_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/tickets/*/assign").hasAnyRole("COMPANY_ADMIN", "SUPER_ADMIN")
                        .anyRequest().authenticated())
                .headers(headers -> headers.frameOptions(frame -> frame.disable())) // Allow H2 Console in iframe
                .sessionManagement(sess -> sess.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> writeSecurityError(
                                response,
                                HttpServletResponse.SC_UNAUTHORIZED,
                                "AUTHENTICATION_REQUIRED",
                                "Oturum bulunamadı veya süresi doldu."))
                        .accessDeniedHandler((request, response, exception) -> writeSecurityError(
                                response,
                                HttpServletResponse.SC_FORBIDDEN,
                                "ACCESS_DENIED",
                                "Bu işlem için yetkiniz bulunmamaktadır.")))
                .authenticationProvider(authenticationProvider)
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(uploadSecurityFilter, JwtAuthenticationFilter.class);

        return http.build();
    }

    private static void writeSecurityError(HttpServletResponse response, int status, String code, String message)
            throws java.io.IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"status\":" + status
                + ",\"code\":\"" + code
                + "\",\"message\":\"" + message + "\"}");
    }
}
