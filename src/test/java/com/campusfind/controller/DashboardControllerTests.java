package com.campusfind.controller;

import com.campusfind.entity.Item;
import com.campusfind.entity.ItemHistory;
import com.campusfind.entity.User;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.enums.Role;
import com.campusfind.repository.ItemHistoryRepository;
import com.campusfind.repository.ItemRepository;
import com.campusfind.repository.UserRepository;
import com.campusfind.security.CustomUserDetails;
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
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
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

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        itemHistoryRepository.deleteAll();
        itemRepository.deleteAll();
    }

    @Test
    @DisplayName("Anonymous GET / and GET /dashboard redirect to /login and never render operational dashboard")
    void anonymousRootAndDashboardRedirectToLogin() throws Exception {
        mockMvc.perform(get("/").with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        mockMvc.perform(get("/dashboard").with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        // Guest login/register pages hide authenticated operational navigation links
        mockMvc.perform(get("/login").with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("Item Catalog");
                    assertThat(html).doesNotContain("Report Lost");
                    assertThat(html).doesNotContain("Report Found");
                    assertThat(html).doesNotContain("/actuator/health");
                });
    }

    @Test
    @DisplayName("Authenticated STUDENT dashboard renders personal metrics only with no global analytics or verification queues")
    void studentDashboardShowsPersonalDataOnlyAndExcludesGlobalAnalytics() throws Exception {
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

        // Ordinary authenticated student sees student portal only (no global stats, queues, recentItems, or audit feed)
        mockMvc.perform(get("/dashboard").with(user("other.student@college.edu").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(model().attribute("isAdmin", false))
                .andExpect(model().attributeExists("myItems", "myItemCount", "myActiveCount", "myPendingCount", "myRecoveredCount"))
                .andExpect(model().attributeDoesNotExist(
                        "totalCount", "lostCount", "foundCount", "resolvedCount",
                        "inCustodyCount", "pendingVerificationCount", "recoveryRate",
                        "categoryCounts", "statusDistribution", "reportTypeDistribution",
                        "recentItems", "recentActivities", "verificationQueue"))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("My Campus Recovery Portal");
                    assertThat(html).doesNotContain("Live Recovery Operations Analytics");
                    assertThat(html).doesNotContain("Recent Campus Reports");
                    assertThat(html).doesNotContain("Verification &amp; Custody Review Queue");
                    assertThat(html).doesNotContain("Custody Audit Feed");
                    assertThat(html).doesNotContain("priya.private@college.edu");
                    assertThat(html).doesNotContain("Priya Nair");
                    assertThat(html).doesNotContain("Matched at desk");
                    assertThat(html).doesNotContain("by Student Owner");
                    assertThat(html).doesNotContain("by Officer Raman");
                });

        // Admin retains full global analytics, recentItems, verificationQueue, and audit feed
        mockMvc.perform(get("/").with(user("admin@campusfind.edu").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(model().attribute("isAdmin", true))
                .andExpect(model().attributeExists(
                        "totalCount", "lostCount", "foundCount", "resolvedCount",
                        "inCustodyCount", "pendingVerificationCount", "recoveryRate",
                        "categoryCounts", "statusDistribution", "reportTypeDistribution",
                        "recentItems", "recentActivities", "verificationQueue"))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Live Recovery Operations Analytics");
                    assertThat(html).contains("Recent Campus Reports");
                    assertThat(html).contains("priya.private@college.edu");
                    assertThat(html).contains("by Officer Raman");
                });
    }

    @Test
    @DisplayName("SEC-02: Dashboard My Reports uses linked User FK only and does not claim legacy unlinked email records")
    void dashboardMyReportsPrefersLinkedUserFkAndPreservesLegacyFallback() throws Exception {
        User studentA = userRepository.findByEmailIgnoreCase("dash.a@college.edu")
                .orElseGet(() -> userRepository.save(new User("Student A", "dash.a@college.edu", "DA01", "hash", Role.STUDENT)));
        User studentB = userRepository.findByEmailIgnoreCase("dash.b@college.edu")
                .orElseGet(() -> userRepository.save(new User("Student B", "dash.b@college.edu", "DB01", "hash", Role.STUDENT)));

        // Item 1: Linked to Student A (even with mismatching email column pointing at B, FK must govern)
        Item linkedToA = new Item(
                "Linked A Laptop Charger",
                ItemCategory.ELECTRONICS,
                "USB-C charger",
                "Lab 1",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Student A",
                LocalDateTime.now().minusHours(3)
        );
        linkedToA.setReporter(studentA);
        linkedToA.setReporterEmail("dash.b@college.edu");
        itemService.reportItem(linkedToA, "Linked A report");

        // Item 2: Legacy unlinked report with Student B's email (must NOT be auto-claimed by Student B)
        Item legacyForB = new Item(
                "Legacy B Water Bottle",
                ItemCategory.OTHERS,
                "Green steel flask",
                "Gym",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Student B",
                LocalDateTime.now().minusHours(2)
        );
        legacyForB.setReporterEmail("DASH.B@college.edu");
        itemService.reportItem(legacyForB, "Legacy unlinked report");

        CustomUserDetails detailsA = new CustomUserDetails(studentA);
        CustomUserDetails detailsB = new CustomUserDetails(studentB);

        mockMvc.perform(get("/dashboard").with(user(detailsA)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var myItems = (java.util.List<Item>) result.getModelAndView().getModel().get("myItems");
                    assertThat(myItems).extracting(Item::getTitle).containsExactly("Linked A Laptop Charger");
                });

        mockMvc.perform(get("/dashboard").with(user(detailsB)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var myItems = (java.util.List<Item>) result.getModelAndView().getModel().get("myItems");
                    assertThat(myItems).isEmpty();
                });
    }

    @Test
    @DisplayName("Admin dashboard retains verification queue and global items while anonymous / is blocked")
    void adminDashboardRetainsVerificationQueueWhileAnonymousBlocked() throws Exception {
        Item queuedItem = new Item(
                "Silver Tablet belonging to Rohan 9876543210",
                ItemCategory.ELECTRONICS,
                "Private description with secret serial 998877",
                "Academic Block B Room 204 Counter 3",
                ReportType.FOUND,
                ItemStatus.VERIFYING_OWNERSHIP,
                "Rohan Confidential",
                LocalDateTime.of(2026, 11, 14, 16, 43)
        );
        queuedItem.setBrand("Samsung");
        queuedItem.setCustodyLocation("Locked Vault Locker #7");
        queuedItem.setSpecificLocationDetails("Seminar Room 204 Front Desk");
        queuedItem.setDistinguishingFeatures("Cracked top corner");
        queuedItem.setReporterEmail("rohan.hidden@college.edu");
        Item savedQueued = itemService.reportItem(queuedItem, "Intake record", "Officer Private");
        itemService.updateItemStatus(
                savedQueued.getId(),
                ItemStatus.VERIFYING_OWNERSHIP,
                "Internal verification note: passport check pending",
                "Officer Private"
        );

        mockMvc.perform(get("/").with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        mockMvc.perform(get("/dashboard").with(user("admin@campusfind.edu").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("verificationQueue", "recentActivities", "recentItems"))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Verification &amp; Custody Review Queue");
                    assertThat(html).contains("Custody Audit Feed");
                    assertThat(html).contains("Silver Tablet belonging to Rohan");
                });
    }
}
