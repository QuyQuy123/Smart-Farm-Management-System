package com.farmshift.backendFarmShift.config;

import com.farmshift.backendFarmShift.security.CustomUserDetailsService;
import com.farmshift.backendFarmShift.security.HttpRateLimitFilter;
import com.farmshift.backendFarmShift.security.JwtAuthFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.List;

/**
 * Spring Security configuration.
 *
 * <ul>
 *   <li>Stateless JWT sessions (no server-side session state)</li>
 *   <li>CSRF disabled — safe for stateless REST APIs consumed by Flutter clients</li>
 *   <li>Public endpoints: {@code /api/auth/**}</li>
 *   <li>All other endpoints require a valid JWT</li>
 *   <li>Method-level RBAC via {@code @PreAuthorize} enabled by {@link EnableMethodSecurity}</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final HttpRateLimitFilter httpRateLimitFilter;
    private final CustomUserDetailsService userDetailsService;
    private final CorsOriginsProperties corsOrigins;

    @Bean
    public FilterRegistrationBean<HttpRateLimitFilter> httpRateLimitFilterRegistration(HttpRateLimitFilter filter) {
        FilterRegistrationBean<HttpRateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Disable CSRF — not needed for stateless JWT APIs
                .csrf(AbstractHttpConfigurer::disable)

                // Enable CORS using our configured source
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                // No HTTP session — every request must carry its own JWT
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"success\":false,\"message\":\"Vui lòng đăng nhập để tiếp tục.\",\"errorCode\":\"MSG06\"}");
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"success\":false,\"message\":\"Bạn không có quyền thực hiện hành động này.\",\"errorCode\":\"MSG05\"}");
                        }))

                // Authorization rules
                .authorizeHttpRequests(auth -> auth
                        // Public auth endpoints
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/phone-camera/publish/*").permitAll()
                        .requestMatchers("/api/phone-camera/**").hasAuthority("ROLE_FARM_OWNER")
                        // Public health check endpoints for UptimeRobot / Render keep-alive
                        .requestMatchers("/api/health", "/health").permitAll()
                        // STOMP WebSocket endpoint (JWT validated on STOMP CONNECT frame)
                        .requestMatchers("/api/ws", "/api/ws/**").permitAll()
                        // Actuator health check (add more granular rules as needed)
                        .requestMatchers("/actuator/health").permitAll()
                        // All other endpoints require an authenticated JWT
                        .anyRequest().authenticated()
                )

                // Protect endpoints early against request/auth floods while preserving CORS headers
                .addFilterAfter(httpRateLimitFilter, CorsFilter.class)

                // Plug in our JWT filter before Spring's UsernamePasswordAuthenticationFilter
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)

                // Wire our custom UserDetailsService + BCrypt provider
                .authenticationProvider(authenticationProvider());

        return http.build();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    /**
     * CORS policy — allows the React dev server (localhost:5173) and
     * production frontend origins to reach the API.
     * Adjust allowed origins before deploying to production.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(corsOrigins.getAllowedOriginPatterns());
        config.setAllowedOrigins(corsOrigins.getAllowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    /**
     * Expose the {@link AuthenticationManager} as a Spring Bean so
     * {@link com.farmshift.backendFarmShift.service.AuthService} can call it directly.
     */
    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    /**
     * BCrypt with default strength (10 rounds).
     * Upgrade to strength 12 for higher-security environments.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
