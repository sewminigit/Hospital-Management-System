package com.hms.config;

import com.hms.security.*;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.cors.*;
import java.util.List;

@Configuration
@EnableWebSecurity
@org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
public class SecurityConfiguration {
    private final SecurityProperties properties;
    public SecurityConfiguration(SecurityProperties properties) { this.properties = properties; }
    @Bean org.springframework.security.crypto.password.PasswordEncoder passwordEncoder() { return new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12); }
    @Bean CorsConfigurationSource corsConfigurationSource() { var config = new CorsConfiguration(); config.setAllowedOrigins(origins()); config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "OPTIONS")); config.setAllowedHeaders(List.of("Content-Type", "Authorization", "X-XSRF-TOKEN")); config.setAllowCredentials(true); config.setMaxAge(3600L); var source = new UrlBasedCorsConfigurationSource(); source.registerCorsConfiguration("/**", config); return source; }
    private List<String> origins() { String value = properties.cors().allowedOrigins(); return value == null || value.isBlank() ? List.of() : List.of(value.split(",")).stream().map(String::trim).toList(); }
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter, MustChangePasswordFilter passwordFilter, ApiSecurityHandlers handlers, @org.springframework.beans.factory.annotation.Value("${springdoc.api-docs.enabled:true}") boolean apiDocsEnabled) throws Exception {
        var csrf = CookieCsrfTokenRepository.withHttpOnlyFalse(); csrf.setCookiePath("/"); csrf.setHeaderName("X-XSRF-TOKEN"); csrf.setCookieCustomizer(cookie -> cookie.secure(properties.jwt().cookieSecure()).sameSite("Lax"));
        return http.cors(cors -> cors.configurationSource(corsConfigurationSource())).csrf(config -> config.csrfTokenRepository(csrf).csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
                .authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers("/actuator/health").permitAll();
                    authorize.requestMatchers("/v1/auth/csrf", "/v1/auth/login", "/v1/auth/refresh").permitAll();
                    if (apiDocsEnabled) authorize.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    authorize.anyRequest().authenticated();
                })
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(handlers).accessDeniedHandler(handlers))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class).addFilterAfter(passwordFilter, JwtAuthenticationFilter.class)
                .build();
    }
}
