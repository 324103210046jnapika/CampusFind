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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.logout;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
}
