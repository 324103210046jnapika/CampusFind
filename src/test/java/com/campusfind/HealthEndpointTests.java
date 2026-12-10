package com.campusfind;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test verifying that Spring Boot Actuator endpoints
 * expose only minimal status publicly while restricting details and info to ADMIN.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HealthEndpointTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("GET /actuator/health returns minimal status UP without operational details for anonymous and STUDENT callers")
    void healthEndpointReturnsMinimalStatusWithoutDetailsForNonAdmins() throws Exception {
        mockMvc.perform(get("/actuator/health").with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());

        mockMvc.perform(get("/actuator/health").with(user("student@college.edu").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    @DisplayName("GET /actuator/health includes details for ADMIN")
    void healthEndpointIncludesDetailsForAdmin() throws Exception {
        mockMvc.perform(get("/actuator/health").with(user("admin@campusfind.edu").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").exists());
    }

    @Test
    @DisplayName("GET /actuator/info is restricted to ADMIN only")
    void infoEndpointRestrictedToAdmin() throws Exception {
        mockMvc.perform(get("/actuator/info").with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        mockMvc.perform(get("/actuator/info").with(user("student@college.edu").roles("STUDENT")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/actuator/info").with(user("admin@campusfind.edu").roles("ADMIN")))
                .andExpect(status().isOk());
    }
}
