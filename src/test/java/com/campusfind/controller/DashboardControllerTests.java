package com.campusfind.controller;

import com.campusfind.entity.Item;
import com.campusfind.entity.ItemHistory;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.repository.ItemHistoryRepository;
import com.campusfind.repository.ItemRepository;
import com.campusfind.service.ItemService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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

    @Autowired
    private ItemService itemService;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private ItemHistoryRepository itemHistoryRepository;

    @BeforeEach
    void setUp() {
        itemHistoryRepository.deleteAll();
        itemRepository.deleteAll();
    }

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

    @Test
    @DisplayName("Dashboard activity feed sanitizes email addresses for public/student views but retains for ADMIN")
    void dashboardActivityFeedSanitizesEmailsForPublicAndStudent() throws Exception {
        Item lost = new Item(
                "Blue Backpack",
                ItemCategory.BAGS_WALLETS,
                "Lost near auditorium",
                "Auditorium Foyer",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Priya Nair",
                LocalDateTime.now().minusHours(2)
        );
        lost.setReporterEmail("priya.private@college.edu");
        Item savedLost = itemService.reportItem(lost, "Initial lost report");

        itemService.updateItemStatus(savedLost.getId(), ItemStatus.POTENTIALLY_FOUND, "Matched at desk", "Officer Raman");

        // Simulate legacy history record storing student's raw email in changedBy
        ItemHistory legacySelfRecovery = new ItemHistory(
                savedLost,
                ItemStatus.POTENTIALLY_FOUND,
                ItemStatus.RETURNED,
                "Self-recovered by student owner.",
                "priya.private@college.edu"
        );
        itemHistoryRepository.save(legacySelfRecovery);

        // Anonymous visitor cannot see raw email in Custody Audit Feed
        mockMvc.perform(get("/").with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("recentActivities"))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("priya.private@college.edu");
                    assertThat(html).contains("by Student Owner");
                    assertThat(html).contains("by Officer Raman");
                });

        // Ordinary authenticated student cannot see raw email in Custody Audit Feed
        mockMvc.perform(get("/dashboard").with(user("other.student@college.edu").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("priya.private@college.edu");
                    assertThat(html).contains("by Student Owner");
                    assertThat(html).contains("by Officer Raman");
                });

        // Admin retains visibility of original legacy actor identity
        mockMvc.perform(get("/").with(user("admin@campusfind.edu").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("priya.private@college.edu");
                    assertThat(html).contains("by Officer Raman");
                });
    }
}
