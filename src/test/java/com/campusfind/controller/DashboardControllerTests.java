package com.campusfind.controller;

import com.campusfind.dto.PublicItemView;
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

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        itemHistoryRepository.deleteAll();
        itemRepository.deleteAll();
    }

    @Test
    @DisplayName("GET / returns 200 OK and renders index view with public metrics only for anonymous visitors")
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
                .andExpect(model().attributeDoesNotExist("verificationQueue"))
                .andExpect(model().attributeDoesNotExist("recentActivities"))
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
    @DisplayName("Dashboard verification queue and activity feed are hidden from public/students and retained for ADMIN")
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

        // Anonymous visitor cannot see Custody Audit Feed, Verification Queue, email, or private remarks
        mockMvc.perform(get("/").with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("recentActivities"))
                .andExpect(model().attributeDoesNotExist("verificationQueue"))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("priya.private@college.edu");
                    assertThat(html).doesNotContain("Priya Nair");
                    assertThat(html).doesNotContain("Matched at desk");
                    assertThat(html).doesNotContain("by Student Owner");
                    assertThat(html).doesNotContain("by Officer Raman");
                });

        // Ordinary authenticated student cannot see global Custody Audit Feed or Verification Queue
        mockMvc.perform(get("/dashboard").with(user("other.student@college.edu").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("recentActivities"))
                .andExpect(model().attributeDoesNotExist("verificationQueue"))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("priya.private@college.edu");
                    assertThat(html).doesNotContain("Priya Nair");
                    assertThat(html).doesNotContain("Matched at desk");
                    assertThat(html).doesNotContain("by Student Owner");
                    assertThat(html).doesNotContain("by Officer Raman");
                });

        // Admin retains visibility of global activity feed including original legacy actor identity
        mockMvc.perform(get("/").with(user("admin@campusfind.edu").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("recentActivities"))
                .andExpect(model().attributeExists("verificationQueue"))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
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
    @DisplayName("CF-SEC-01: Anonymous GET / does not expose unsafe titles, exact locations, verification queue, or private activity")
    void anonymousHomeDoesNotExposeVerificationQueueOrPrivateActivity() throws Exception {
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
        Item saved = itemService.reportItem(queuedItem, "Internal verification note: passport check pending", "Officer Private");

        mockMvc.perform(get("/").with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("verificationQueue"))
                .andExpect(model().attributeDoesNotExist("recentActivities"))
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var recentItems = (java.util.List<?>) result.getModelAndView().getModel().get("recentItems");
                    assertThat(recentItems).isNotEmpty();
                    assertThat(recentItems.get(0)).isInstanceOf(PublicItemView.class);
                    PublicItemView publicItem = (PublicItemView) recentItems.get(0);
                    assertThat(publicItem.getTitle()).isEqualTo("Found Item - Electronics & Gadgets");
                    assertThat(publicItem.getLocation()).isEqualTo("Academic & Lab Area");
                    assertThat(publicItem.getEventDate()).isEqualTo(java.time.LocalDate.of(2026, 11, 14));
                    assertThat(publicItem.getSafeSummary()).contains("Academic & Lab Area");

                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Found Item - Electronics &amp; Gadgets");
                    assertThat(html).contains("Academic &amp; Lab Area");
                    assertThat(html).contains("14 Nov 2026");
                    assertThat(html).doesNotContain("16:43");
                    assertThat(html).doesNotContain("Silver Tablet");
                    assertThat(html).doesNotContain("9876543210");
                    assertThat(html).doesNotContain("Academic Block B");
                    assertThat(html).doesNotContain("Room 204");
                    assertThat(html).doesNotContain("Counter 3");
                    assertThat(html).doesNotContain("Verification &amp; Custody Review Queue");
                    assertThat(html).doesNotContain("Custody Audit Feed");
                    assertThat(html).doesNotContain("Locked Vault Locker #7");
                    assertThat(html).doesNotContain("Rohan Confidential");
                    assertThat(html).doesNotContain("rohan.hidden@college.edu");
                    assertThat(html).doesNotContain("Internal verification note: passport check pending");
                    assertThat(html).doesNotContain("Officer Private");
                    assertThat(html).doesNotContain("secret serial 998877");
                    assertThat(html).doesNotContain("Seminar Room 204 Front Desk");
                    assertThat(html).doesNotContain("Cracked top corner");
                    assertThat(html).doesNotContain("Ticket #" + saved.getId());
                });
    }
}
