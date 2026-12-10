package com.campusfind.security;

import com.campusfind.entity.Item;
import com.campusfind.entity.User;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.enums.Role;
import com.campusfind.repository.ItemRepository;
import com.campusfind.repository.UserRepository;
import com.campusfind.service.ItemService;
import com.campusfind.service.UserService;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ApplicationEventMulticaster;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.session.HttpSessionCreatedEvent;
import org.springframework.security.web.session.HttpSessionDestroyedEvent;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.logout;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Comprehensive integration tests verifying authentication, registration,
 * role-based access control (RBAC), password hashing, and CSRF protection.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAuthenticationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private ItemService itemService;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private HttpSessionEventPublisher httpSessionEventPublisher;

    @MockBean
    private JavaMailSender mailSender;

    private Item sampleItem;

    @BeforeEach
    void setUp() {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));

        itemRepository.deleteAll();
        userRepository.deleteAll();

        // Create a sample item for status transition checks
        Item item = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Casio scientific calculator with grey cover",
                "Library 2nd Floor",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Test Student",
                LocalDateTime.now().minusHours(1)
        );
        sampleItem = itemService.reportItem(item, "Initial lost notice");
    }

    @Test
    @DisplayName("GET /login renders the custom login view for unauthenticated users")
    void getLoginRendersView() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/login"));
    }

    @Test
    @DisplayName("GET /register renders registration form with empty userForm")
    void getRegisterRendersView() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/register"))
                .andExpect(model().attributeExists("userForm"));
    }

    @Test
    @DisplayName("POST /register successfully registers student with BCrypt hash and STUDENT role")
    void successfulRegistration() throws Exception {
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("fullName", "Ananya Sharma")
                        .param("email", "ananya@college.edu")
                        .param("studentId", "324103210088")
                        .param("password", "Pass@Word123")
                        .param("confirmPassword", "Pass@Word123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered=true"));

        Optional<User> registeredOpt = userRepository.findByEmailIgnoreCase("ananya@college.edu");
        assertThat(registeredOpt).isPresent();
        User registered = registeredOpt.get();
        assertThat(registered.getFullName()).isEqualTo("Ananya Sharma");
        assertThat(registered.getRole()).isEqualTo(Role.STUDENT);
        assertThat(registered.getStudentId()).isEqualTo("324103210088");

        // Verify password is BCrypt hashed (starts with $2a$ or $2b$)
        assertThat(registered.getPassword()).startsWith("$2");
        assertThat(passwordEncoder.matches("Pass@Word123", registered.getPassword())).isTrue();
    }

    @Test
    @DisplayName("POST /register rejects duplicate email registration")
    void duplicateEmailRejection() throws Exception {
        // Pre-create user
        userService.createStudentUser("Existing User", "existing@college.edu", "111222", "Secure@123");

        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("fullName", "Another Student")
                        .param("email", "existing@college.edu")
                        .param("studentId", "333444")
                        .param("password", "Pass@Word123")
                        .param("confirmPassword", "Pass@Word123"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/register"))
                .andExpect(model().hasErrors());
    }

    @Test
    @DisplayName("POST /register rejects mismatched confirm password")
    void passwordMismatchRejection() throws Exception {
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("fullName", "Rohan Verma")
                        .param("email", "rohan@college.edu")
                        .param("studentId", "555666")
                        .param("password", "Pass@Word123")
                        .param("confirmPassword", "DifferentPassword123"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/register"))
                .andExpect(model().hasErrors());
    }

    @Test
    @DisplayName("Spring Security login succeeds with valid credentials and redirects to dashboard")
    void successfulLogin() throws Exception {
        userService.createStudentUser("Ravi Kumar", "ravi@college.edu", "777888", "Student@123");

        mockMvc.perform(formLogin("/login")
                        .user("email", "ravi@college.edu")
                        .password("password", "Student@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    @DisplayName("Spring Security login fails with invalid password and redirects to /login?error=true")
    void invalidLoginFails() throws Exception {
        userService.createStudentUser("Ravi Kumar", "ravi@college.edu", "777888", "Student@123");

        mockMvc.perform(formLogin("/login")
                        .user("email", "ravi@college.edu")
                        .password("password", "WrongPassword!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=true"));
    }

    @Test
    @DisplayName("Spring Security logout clears session and redirects to /login?logout=true")
    void logoutSucceeds() throws Exception {
        mockMvc.perform(logout("/logout"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?logout=true"));
    }

    @Test
    @WithMockUser(username = "student@college.edu", roles = {"STUDENT"})
    @DisplayName("STUDENT role can access report lost and report found forms")
    void studentCanAccessReportForms() throws Exception {
        mockMvc.perform(get("/items/report/lost"))
                .andExpect(status().isOk())
                .andExpect(view().name("items/report-lost"));

        mockMvc.perform(get("/items/report/found"))
                .andExpect(status().isOk())
                .andExpect(view().name("items/report-found"));
    }

    @Test
    @WithMockUser(username = "student@college.edu", roles = {"STUDENT"})
    @DisplayName("STUDENT role is FORBIDDEN (403) from executing administrative status transitions")
    void studentForbiddenFromAdminStatusUpdate() throws Exception {
        mockMvc.perform(post("/items/{id}/status", sampleItem.getId())
                        .with(csrf())
                        .param("newStatus", "POTENTIALLY_FOUND")
                        .param("changedBy", "Student Impersonator")
                        .param("remarks", "Unauthorized update attempt"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("ADMIN role is AUTHORIZED (302) to execute status transitions")
    void adminAllowedToUpdateStatus() throws Exception {
        mockMvc.perform(post("/items/{id}/status", sampleItem.getId())
                        .with(csrf())
                        .param("newStatus", "POTENTIALLY_FOUND")
                        .param("changedBy", "Officer Sharma")
                        .param("remarks", "Authorized desk handover match"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + sampleItem.getId()));

        Item updated = itemService.getItemById(sampleItem.getId());
        assertThat(updated.getStatus()).isEqualTo(ItemStatus.POTENTIALLY_FOUND);
    }

    @Test
    @DisplayName("Anonymous access to protected /items/report/lost redirects to login")
    void unauthorizedAccessRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/items/report/lost"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
    }

    @Test
    @WithMockUser(username = "student@college.edu", roles = {"STUDENT"})
    @DisplayName("POST request without CSRF token is rejected with 403 Forbidden")
    void csrfProtectionEnforced() throws Exception {
        mockMvc.perform(post("/items/report/lost")
                        // Omitting .with(csrf())
                        .param("title", "No CSRF Test")
                        .param("category", "KEYS")
                        .param("description", "Keys without token")
                        .param("location", "Hostel")
                        .param("reporterName", "Test")
                        .param("dateEvent", LocalDateTime.now().minusMinutes(5).toString().substring(0, 16)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Anonymous POST to /items/{id}/self-recover redirects to login")
    void anonymousSelfRecoverRedirectsToLogin() throws Exception {
        mockMvc.perform(post("/items/{id}/self-recover", sampleItem.getId())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
    }

    @Test
    @WithMockUser(username = "teststudent@college.edu", roles = {"STUDENT"})
    @DisplayName("Authenticated STUDENT is permitted by Spring Security to reach /items/{id}/self-recover (not 403)")
    void studentPermittedBySecurityForSelfRecover() throws Exception {
        mockMvc.perform(post("/items/{id}/self-recover", sampleItem.getId())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + sampleItem.getId()));
    }

    @Test
    @DisplayName("Anonymous POST to /items/{id}/contact-owner redirects to login")
    void anonymousPostContactOwnerRedirectsToLogin() throws Exception {
        mockMvc.perform(post("/items/{id}/contact-owner", sampleItem.getId())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
    }

    @Test
    @WithMockUser(username = "teststudent@college.edu", roles = {"STUDENT"})
    @DisplayName("Authenticated STUDENT is forbidden from POST /items/{id}/contact-owner (HTTP 403)")
    void studentPostContactOwnerIsForbidden() throws Exception {
        mockMvc.perform(post("/items/{id}/contact-owner", sampleItem.getId())
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("Authenticated ADMIN is authorized to POST /items/{id}/contact-owner")
    void adminPostContactOwnerIsAuthorized() throws Exception {
        mockMvc.perform(post("/items/{id}/contact-owner", sampleItem.getId())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + sampleItem.getId()));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("POST /items/{id}/contact-owner without CSRF token is FORBIDDEN (HTTP 403)")
    void contactOwnerWithoutCsrfIsForbidden() throws Exception {
        mockMvc.perform(post("/items/{id}/contact-owner", sampleItem.getId()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ApplicationContext registers HttpSessionEventPublisher bean for session lifecycle events")
    void applicationContextRegistersHttpSessionEventPublisherBean() {
        assertThat(httpSessionEventPublisher).isNotNull();
        assertThat(applicationContext.getBeansOfType(HttpSessionEventPublisher.class)).hasSize(1);
    }

    @Test
    @DisplayName("Remember-me login issues 14-day cookie and authenticates follow-up requests using externalized test key")
    void rememberMeAuthenticationWorksWithExternalizedKey() throws Exception {
        userService.createStudentUser("Meera Nair", "meera@college.edu", "888999", "Student@123");

        MvcResult loginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "meera@college.edu")
                        .param("password", "Student@123")
                        .param("remember-me", "on"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();

        Cookie rememberMeCookie = loginResult.getResponse().getCookie("remember-me");
        assertThat(rememberMeCookie).isNotNull();
        assertThat(rememberMeCookie.getValue()).isNotBlank();
        assertThat(rememberMeCookie.getMaxAge()).isEqualTo(86400 * 14);

        // Fresh stateless request carrying only remember-me cookie (no HttpSession) must authenticate cleanly
        mockMvc.perform(get("/items/report/lost").cookie(rememberMeCookie))
                .andExpect(status().isOk())
                .andExpect(view().name("items/report-lost"));

        // Tampered remember-me cookie must not authenticate
        Cookie tamperedCookie = new Cookie("remember-me", rememberMeCookie.getValue() + "tampered");
        mockMvc.perform(get("/items/report/lost").cookie(tamperedCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        // Logout clears remember-me cookie
        MvcResult logoutResult = mockMvc.perform(post("/logout")
                        .with(csrf())
                        .cookie(rememberMeCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?logout=true"))
                .andReturn();
        Cookie clearedCookie = logoutResult.getResponse().getCookie("remember-me");
        assertThat(clearedCookie).isNotNull();
        assertThat(clearedCookie.getMaxAge()).isZero();
    }

    @Test
    @DisplayName("Production configuration fails clearly when REMEMBER_ME_KEY is missing or blank")
    void productionConfigurationFailsWhenRememberMeKeyMissingOrBlank() {
        WebApplicationContextRunner prodRunner = new WebApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(
                        PropertyPlaceholderAutoConfiguration.class,
                        WebMvcAutoConfiguration.class))
                .withBean(CustomUserDetailsService.class, () -> mock(CustomUserDetailsService.class))
                .withBean(AuthenticationConfiguration.class, () -> mock(AuthenticationConfiguration.class))
                .withUserConfiguration(SecurityConfig.class);

        if (System.getenv("REMEMBER_ME_KEY") == null) {
            prodRunner.withPropertyValues("spring.profiles.active=prod")
                    .run(context -> {
                        assertThat(context).hasFailed();
                        assertThat(context.getStartupFailure())
                                .hasStackTraceContaining("REMEMBER_ME_KEY");
                    });
        }

        prodRunner.withPropertyValues("spring.profiles.active=prod", "REMEMBER_ME_KEY=")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining("REMEMBER_ME_KEY")
                            .hasStackTraceContaining("non-blank");
                });

        prodRunner.withPropertyValues("spring.profiles.active=prod", "REMEMBER_ME_KEY=   ")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining("REMEMBER_ME_KEY")
                            .hasStackTraceContaining("non-blank");
                });

        // Confirm valid non-blank REMEMBER_ME_KEY allows SecurityConfig instantiation in prod profile
        prodRunner.withPropertyValues("spring.profiles.active=prod", "REMEMBER_ME_KEY=valid-ephemeral-unit-test-value")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(SecurityConfig.class);
                    assertThat(context).hasSingleBean(HttpSessionEventPublisher.class);
                });
    }

    @Test
    @DisplayName("HttpSessionEventPublisher publishes HttpSessionCreatedEvent and HttpSessionDestroyedEvent to ApplicationContext")
    void httpSessionEventPublisherPublishesSessionLifecycleEvents() throws Exception {
        userService.createStudentUser("Lifecycle Student", "lifecycle@college.edu", "999000", "Student@123");

        MvcResult loginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "lifecycle@college.edu")
                        .param("password", "Student@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();

        HttpSession session = loginResult.getRequest().getSession(false);
        assertThat(session).isNotNull();

        List<String> createdSessionIds = new ArrayList<>();
        List<String> destroyedSessionIds = new ArrayList<>();

        ApplicationEventMulticaster multicaster = applicationContext.getBean(ApplicationEventMulticaster.class);
        ApplicationListener<ApplicationEvent> listener = event -> {
            if (event instanceof HttpSessionCreatedEvent created) {
                createdSessionIds.add(created.getSession().getId());
            } else if (event instanceof HttpSessionDestroyedEvent destroyed) {
                destroyedSessionIds.add(destroyed.getId());
            }
        };

        multicaster.addApplicationListener(listener);
        try {
            HttpSessionEvent sessionEvent = new HttpSessionEvent(session);
            httpSessionEventPublisher.sessionCreated(sessionEvent);
            httpSessionEventPublisher.sessionDestroyed(sessionEvent);
        } finally {
            multicaster.removeApplicationListener(listener);
        }

        assertThat(createdSessionIds).containsExactly(session.getId());
        assertThat(destroyedSessionIds).containsExactly(session.getId());
    }

    @Test
    @DisplayName("Session concurrency enforces max 2 active sessions per user, expires oldest on 3rd login, and cleans up destroyed sessions")
    void sessionConcurrencyEnforcesMaxTwoSessionsAndExpiresOldest() throws Exception {
        userService.createStudentUser("Concurrent Student", "concurrent@college.edu", "999111", "Student@123");

        MockHttpSession session1 = new MockHttpSession(webApplicationContext.getServletContext());
        MockHttpSession session2 = new MockHttpSession(webApplicationContext.getServletContext());
        MockHttpSession session3 = new MockHttpSession(webApplicationContext.getServletContext());

        // Logins 1 and 2 succeed and both remain active
        mockMvc.perform(post("/login").session(session1).with(csrf())
                        .param("email", "concurrent@college.edu")
                        .param("password", "Student@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        mockMvc.perform(post("/login").session(session2).with(csrf())
                        .param("email", "concurrent@college.edu")
                        .param("password", "Student@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        mockMvc.perform(get("/items/report/lost").session(session1)).andExpect(status().isOk());
        mockMvc.perform(get("/items/report/lost").session(session2)).andExpect(status().isOk());

        // Login 3 succeeds (maxSessionsPreventsLogin = false) and expires the oldest session (session1)
        mockMvc.perform(post("/login").session(session3).with(csrf())
                        .param("email", "concurrent@college.edu")
                        .param("password", "Student@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        mockMvc.perform(get("/items/report/lost").session(session2)).andExpect(status().isOk());
        mockMvc.perform(get("/items/report/lost").session(session3)).andExpect(status().isOk());

        mockMvc.perform(get("/items/report/lost").session(session1))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This session has been expired")));
        assertThat(session1.isInvalid()).isTrue();

        // After session2 is destroyed via HttpSessionEventPublisher, a new login keeps session3 active
        httpSessionEventPublisher.sessionDestroyed(new HttpSessionEvent(session2));

        MockHttpSession session4 = new MockHttpSession(webApplicationContext.getServletContext());
        mockMvc.perform(post("/login").session(session4).with(csrf())
                        .param("email", "concurrent@college.edu")
                        .param("password", "Student@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        mockMvc.perform(get("/items/report/lost").session(session3)).andExpect(status().isOk());
        mockMvc.perform(get("/items/report/lost").session(session4)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Concurrent session limits are isolated per user and expiring one user's session does not affect another user")
    void sessionConcurrencyLimitsAreIsolatedPerUser() throws Exception {
        userService.createStudentUser("Student Alpha", "alpha@college.edu", "111001", "Student@123");
        userService.createStudentUser("Student Beta", "beta@college.edu", "111002", "Student@123");

        MockHttpSession alpha1 = new MockHttpSession(webApplicationContext.getServletContext());
        MockHttpSession alpha2 = new MockHttpSession(webApplicationContext.getServletContext());
        MockHttpSession beta1 = new MockHttpSession(webApplicationContext.getServletContext());
        MockHttpSession beta2 = new MockHttpSession(webApplicationContext.getServletContext());
        MockHttpSession beta3 = new MockHttpSession(webApplicationContext.getServletContext());

        for (MockHttpSession alphaSession : new MockHttpSession[]{alpha1, alpha2}) {
            mockMvc.perform(post("/login").session(alphaSession).with(csrf())
                            .param("email", "alpha@college.edu")
                            .param("password", "Student@123"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/dashboard"));
        }

        for (MockHttpSession betaSession : new MockHttpSession[]{beta1, beta2, beta3}) {
            mockMvc.perform(post("/login").session(betaSession).with(csrf())
                            .param("email", "beta@college.edu")
                            .param("password", "Student@123"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/dashboard"));
        }

        // Student Beta's oldest session is expired while Beta's 2nd and 3rd remain authenticated
        mockMvc.perform(get("/items/report/lost").session(beta1))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This session has been expired")));
        assertThat(beta1.isInvalid()).isTrue();
        mockMvc.perform(get("/items/report/lost").session(beta2)).andExpect(status().isOk());
        mockMvc.perform(get("/items/report/lost").session(beta3)).andExpect(status().isOk());

        // Student Alpha's 2 active sessions remain completely unaffected
        mockMvc.perform(get("/items/report/lost").session(alpha1)).andExpect(status().isOk());
        mockMvc.perform(get("/items/report/lost").session(alpha2)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("POST /register cannot escalate privileges to ADMIN via injected request parameters")
    void registrationCannotEscalateToAdminRole() throws Exception {
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("fullName", "Sneaky User")
                        .param("email", "sneaky@college.edu")
                        .param("studentId", "123456")
                        .param("password", "Pass@Word123")
                        .param("confirmPassword", "Pass@Word123")
                        .param("role", "ADMIN")
                        .param("authorities", "ROLE_ADMIN"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered=true"));

        User registered = userRepository.findByEmailIgnoreCase("sneaky@college.edu").orElseThrow();
        assertThat(registered.getRole()).isEqualTo(Role.STUDENT);

        MockHttpSession sneakySession = new MockHttpSession(webApplicationContext.getServletContext());
        mockMvc.perform(post("/login").session(sneakySession).with(csrf())
                        .param("email", "sneaky@college.edu")
                        .param("password", "Pass@Word123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        mockMvc.perform(get("/admin/users").session(sneakySession))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/items/{id}/status", sampleItem.getId())
                        .session(sneakySession)
                        .with(csrf())
                        .param("newStatus", "POTENTIALLY_FOUND")
                        .param("changedBy", "Sneaky User")
                        .param("remarks", "Attempt"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Authentication-first policy blocks all anonymous operational & unspecified routes while permitting login, register, and static CSS")
    void authenticationFirstGuestPolicyEnforced() throws Exception {
        mockMvc.perform(get("/login")).andExpect(status().isOk());
        mockMvc.perform(get("/register")).andExpect(status().isOk());
        mockMvc.perform(get("/css/campusfind.css")).andExpect(status().isOk());

        for (String protectedGetRoute : new String[]{
                "/", "/dashboard", "/my-items", "/items", "/items/" + sampleItem.getId(),
                "/items/" + sampleItem.getId() + "/photo",
                "/items/report/lost", "/items/report/found",
                "/admin/dashboard", "/admin/users", "/api/items", "/unknown-operational-path"
        }) {
            mockMvc.perform(get(protectedGetRoute))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("http://localhost/login"));
        }

        mockMvc.perform(post("/items/report/lost")
                        .with(csrf())
                        .param("title", "Anon Attempt")
                        .param("category", "KEYS")
                        .param("description", "Anon desc")
                        .param("location", "Library")
                        .param("dateEvent", LocalDateTime.now().minusMinutes(5).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
    }
}
