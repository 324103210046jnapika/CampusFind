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
                        // Static web assets
                        .requestMatchers("/css/**", "/js/**", "/images/**", "/favicon.ico").permitAll()

                        // Actuator health check and info
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()

                        // Public catalog browsing, search, and item detail pages
                        .requestMatchers(HttpMethod.GET, "/", "/dashboard", "/items", "/items/*").permitAll()

                        // Protected item photo streaming (owner or admin enforced in controller)
                        .requestMatchers(HttpMethod.GET, "/items/*/photo").authenticated()

                        // Public authentication endpoints
                        .requestMatchers("/login", "/register").permitAll()

                        // Administrative operations: status transitions, owner notifications & admin paths
                        .requestMatchers(HttpMethod.POST, "/items/*/status", "/items/*/contact-owner").hasRole("ADMIN")
                        .requestMatchers("/admin/**").hasRole("ADMIN")

                        // Authenticated student & admin item reporting, self-recovery, and user actions
                        .requestMatchers(HttpMethod.POST, "/items/*/self-recover").authenticated()
                        .requestMatchers("/items/report/**", "/my-items/**").authenticated()

                        // Any other request requires authentication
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
