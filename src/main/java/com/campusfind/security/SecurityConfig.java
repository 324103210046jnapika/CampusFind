package com.campusfind.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.util.StringUtils;

/**
 * Spring Security 6 configuration establishing role-based authorization,
 * secure form-based login, remember-me token handling, and CSRF protection.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;
    private final String rememberMeKey;

    public SecurityConfig(
            CustomUserDetailsService userDetailsService,
            @Value("${app.security.remember-me.key:}") String rememberMeKey) {
        if (!StringUtils.hasText(rememberMeKey)) {
            throw new IllegalStateException(
                    "Remember-me signing requires the REMEMBER_ME_KEY environment variable "
                    + "(or app.security.remember-me.key property) to be explicitly configured and non-blank. "
                    + "No default remember-me key is provided.");
        }
        this.userDetailsService = userDetailsService;
        this.rememberMeKey = rememberMeKey;
    }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(authorize -> authorize
                        // Required static CSS, JS, images, and favicon only
                        .requestMatchers(HttpMethod.GET, "/css/**", "/js/**", "/images/**", "/favicon.ico").permitAll()

                        // Public authentication and student registration endpoints only
                        .requestMatchers(HttpMethod.GET, "/login", "/register").permitAll()
                        .requestMatchers(HttpMethod.POST, "/register").permitAll()

                        // Minimal unauthenticated liveness/health status probe only (details restricted to ADMIN);
                        // all other actuator endpoints including /actuator/info require ADMIN
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")

                        // Administrative operations: status transitions, owner notifications & admin paths
                        .requestMatchers(HttpMethod.POST, "/items/*/status", "/items/*/contact-owner").hasRole("ADMIN")
                        .requestMatchers("/admin/**").hasRole("ADMIN")

                        // Authenticated student & admin operational routes (dashboard, safe catalog, reporting, self-recovery, photos)
                        .requestMatchers(HttpMethod.GET, "/", "/dashboard", "/my-items/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/items", "/items/*", "/items/*/photo").authenticated()
                        .requestMatchers(HttpMethod.GET, "/items/report/lost", "/items/report/found").authenticated()
                        .requestMatchers(HttpMethod.POST, "/items/report/lost", "/items/report/found", "/items/*/self-recover").authenticated()

                        // Default-deny for all unspecified routes (unauthenticated callers are redirected to /login)
                        .anyRequest().authenticated()
                )
                .formLogin(login -> login
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("email")
                        .passwordParameter("password")
                        .defaultSuccessUrl("/dashboard", false)
                        .failureUrl("/login?error=true")
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout=true")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID", "remember-me")
                        .permitAll()
                )
                .rememberMe(remember -> remember
                        .userDetailsService(userDetailsService)
                        .key(rememberMeKey)
                        .tokenValiditySeconds(86400 * 14) // 14 days
                        .rememberMeParameter("remember-me")
                )
                .sessionManagement(session -> session
                        .maximumSessions(2)
                        .maxSessionsPreventsLogin(false)
                );

        return http.build();
    }
}
