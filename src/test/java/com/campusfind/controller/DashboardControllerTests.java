package com.campusfind.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("GET / returns 200 OK and renders index view with metrics")
    void getRootRendersDashboard() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(model().attributeExists("totalCount"))
                .andExpect(model().attributeExists("lostCount"))
                .andExpect(model().attributeExists("foundCount"))
                .andExpect(model().attributeExists("resolvedCount"))
                .andExpect(model().attributeExists("categoryCounts"))
                .andExpect(model().attributeExists("recentItems"))
                .andExpect(model().attributeExists("verificationQueue"))
                .andExpect(model().attributeExists("recentActivities"))
                .andExpect(model().attributeExists("recoveryRate"));
    }

    @Test
    @DisplayName("GET /dashboard returns 200 OK and renders index view")
    void getDashboardRendersIndex() throws Exception {
        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"));
    }
}
