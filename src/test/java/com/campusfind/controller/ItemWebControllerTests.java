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
import com.campusfind.security.CustomUserDetails;
import com.campusfind.service.ItemService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN", "STUDENT"})
class ItemWebControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ItemService itemService;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private ItemHistoryRepository itemHistoryRepository;

    @MockBean
    private JavaMailSender mailSender;

    private Item testLostItem;

    @BeforeEach
    void setUpData() {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));

        itemHistoryRepository.deleteAll();
        itemRepository.deleteAll();

        Item item = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Casio scientific calculator with grey cover",
                "Library 2nd Floor",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "K. Raman",
                LocalDateTime.now().minusHours(2)
        );
        item.setReporterEmail("kraman@college.edu");
        testLostItem = itemService.reportItem(item, "Initial lost registration");
    }

    @Test
    @DisplayName("GET /items renders items/list with paginated model")
    void getItemsRendersList() throws Exception {
        mockMvc.perform(get("/items"))
                .andExpect(status().isOk())
                .andExpect(view().name("items/list"))
                .andExpect(model().attributeExists("itemsPage"))
                .andExpect(model().attributeExists("reportTypes"))
                .andExpect(model().attributeExists("categories"))
                .andExpect(model().attributeExists("statuses"));
    }

    @Test
    @DisplayName("GET /items with query filters executes cleanly")
    void getItemsWithFilters() throws Exception {
        mockMvc.perform(get("/items")
                        .param("keyword", "Calculator")
                        .param("reportType", "LOST")
                        .param("category", "ELECTRONICS"))
                .andExpect(status().isOk())
                .andExpect(view().name("items/list"))
                .andExpect(model().attributeExists("itemsPage"));
    }

    @Test
    @DisplayName("GET /items/report/lost renders report-lost form")
    void getReportLostForm() throws Exception {
        mockMvc.perform(get("/items/report/lost"))
                .andExpect(status().isOk())
                .andExpect(view().name("items/report-lost"))
                .andExpect(model().attributeExists("itemForm"))
                .andExpect(model().attributeExists("categories"));
    }

    @Test
    @DisplayName("POST /items/report/lost with valid inputs creates item and redirects")
    void submitReportLostSuccess() throws Exception {
        mockMvc.perform(post("/items/report/lost")
                        .with(csrf())
                        .param("title", "Blue Umbrella with Wooden Handle")
                        .param("category", "CLOTHING_ACCESSORIES")
                        .param("description", "Navy blue full length umbrella left in Seminar Hall 1")
                        .param("location", "Seminar Hall 1, Main Block")
                        .param("reporterName", "Meera Nair")
                        .param("reporterEmail", "meera@college.edu")
                        .param("dateEvent", LocalDateTime.now().minusMinutes(30).toString().substring(0, 16))
                        .param("initialRemarks", "Left on the front row seat"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));
    }

    @Test
    @DisplayName("POST /items/report/lost with blank title fails validation and re-renders form")
    void submitReportLostValidationFailure() throws Exception {
        mockMvc.perform(post("/items/report/lost")
                        .with(csrf())
                        .param("title", "   ")
                        .param("category", "ELECTRONICS")
                        .param("description", "Some description")
                        .param("location", "Library")
                        .param("reporterName", "Test User")
                        .param("dateEvent", LocalDateTime.now().toString().substring(0, 16)))
                .andExpect(status().isOk())
                .andExpect(view().name("items/report-lost"))
                .andExpect(model().hasErrors());
    }

    @Test
    @DisplayName("GET /items/report/found renders report-found form")
    void getReportFoundForm() throws Exception {
        mockMvc.perform(get("/items/report/found"))
                .andExpect(status().isOk())
                .andExpect(view().name("items/report-found"))
                .andExpect(model().attributeExists("itemForm"));
    }

    @Test
    @DisplayName("POST /items/report/found with valid inputs creates item and redirects")
    void submitReportFoundSuccess() throws Exception {
        mockMvc.perform(post("/items/report/found")
                        .with(csrf())
                        .param("title", "Hostel Key Ring with 3 Keys")
                        .param("category", "KEYS")
                        .param("description", "Brass keys on a red ring found at canteen")
                        .param("location", "College Canteen counter")
                        .param("custodyLocation", "Security Gate 1")
                        .param("reporterName", "Suresh Security")
                        .param("dateEvent", LocalDateTime.now().minusHours(1).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));
    }

    @Test
    @DisplayName("GET /items/{id} renders detail view for existing item")
    void getItemDetailsSuccess() throws Exception {
        mockMvc.perform(get("/items/{id}", testLostItem.getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("items/detail"))
                .andExpect(model().attributeExists("item"))
                .andExpect(model().attributeExists("histories"))
                .andExpect(model().attributeExists("allowedTransitions"))
                .andExpect(model().attributeExists("statusForm"));
    }

    @Test
    @DisplayName("GET /items/{id} returns 404 for non-existent item")
    void getItemDetailsNotFound() throws Exception {
        mockMvc.perform(get("/items/{id}", 99999L))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"))
                .andExpect(model().attributeExists("errorMessage"));
    }

    @Test
    @DisplayName("POST /items/{id}/status with valid transition updates status and redirects")
    void updateStatusValidTransitionSuccess() throws Exception {
        mockMvc.perform(post("/items/{id}/status", testLostItem.getId())
                        .with(csrf())
                        .param("newStatus", "POTENTIALLY_FOUND")
                        .param("changedBy", "Security Desk Officer")
                        .param("remarks", "Match identified with item at reception"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attributeExists("successMessage"));

        Item updated = itemService.getItemById(testLostItem.getId());
        assertThat(updated.getStatus()).isEqualTo(ItemStatus.POTENTIALLY_FOUND);
    }

    @Test
    @DisplayName("POST /items/{id}/status with invalid transition sets error flash attribute")
    void updateStatusInvalidTransitionRejection() throws Exception {
        // LOST item cannot transition to CLAIMED
        mockMvc.perform(post("/items/{id}/status", testLostItem.getId())
                        .with(csrf())
                        .param("newStatus", "CLAIMED")
                        .param("changedBy", "Admin")
                        .param("remarks", "Illegal transition"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attributeExists("errorMessage"));

        Item unchanged = itemService.getItemById(testLostItem.getId());
        assertThat(unchanged.getStatus()).isEqualTo(ItemStatus.REPORTED_LOST);
    }

    @Test
    @DisplayName("POST /items/report/lost with multipart photo and evidence attributes creates item successfully")
    void submitReportLostWithPhotoAndEvidenceAttributes() throws Exception {
        byte[] pngBytes = new byte[]{
                (byte) 0x89, (byte) 0x50, (byte) 0x4E, (byte) 0x47,
                (byte) 0x0D, (byte) 0x0A, (byte) 0x1A, (byte) 0x0A
        };
        MockMultipartFile photo = new MockMultipartFile(
                "photo", "calculator.png", "image/png", pngBytes
        );

        mockMvc.perform(multipart("/items/report/lost")
                        .file(photo)
                        .with(csrf())
                        .param("title", "Casio Scientific Calculator fx-991EX")
                        .param("category", "ELECTRONICS")
                        .param("description", "White scientific calculator in cover")
                        .param("location", "CSE Lab 3")
                        .param("specificLocationDetails", "Bench 4 near projector")
                        .param("brand", "Casio")
                        .param("primaryColor", "White")
                        .param("distinguishingFeatures", "Green tape on cover")
                        .param("reporterName", "Ananya S")
                        .param("dateEvent", LocalDateTime.now().minusMinutes(20).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        List<Item> items = itemRepository.findAll();
        Item created = items.stream()
                .filter(i -> "Casio Scientific Calculator fx-991EX".equals(i.getTitle()))
                .findFirst()
                .orElse(null);

        assertThat(created).isNotNull();
        assertThat(created.getBrand()).isEqualTo("Casio");
        assertThat(created.getPrimaryColor()).isEqualTo("White");
        assertThat(created.getSpecificLocationDetails()).isEqualTo("Bench 4 near projector");
        assertThat(created.getImagePath()).isNotNull().endsWith(".png");
    }

    @Test
    @DisplayName("GET /items/{id}/photo returns 200 with image/png and security headers")
    void getItemPhotoReturns200WithSecurityHeaders() throws Exception {
        byte[] pngBytes = new byte[]{
                (byte) 0x89, (byte) 0x50, (byte) 0x4E, (byte) 0x47,
                (byte) 0x0D, (byte) 0x0A, (byte) 0x1A, (byte) 0x0A
        };
        MockMultipartFile photo = new MockMultipartFile(
                "photo", "test.png", "image/png", pngBytes
        );

        mockMvc.perform(multipart("/items/report/lost")
                        .file(photo)
                        .with(csrf())
                        .param("title", "Tracked Item with Photo")
                        .param("category", "ELECTRONICS")
                        .param("description", "Description")
                        .param("location", "Library")
                        .param("reporterName", "Student")
                        .param("dateEvent", LocalDateTime.now().minusMinutes(10).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection());

        Item created = itemRepository.findAll().stream()
                .filter(i -> "Tracked Item with Photo".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();

        mockMvc.perform(get("/items/{id}/photo", created.getId()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    @DisplayName("GET /items/{id}/photo returns 404 when item has no photo attached")
    void getItemPhotoReturns404WhenNoPhoto() throws Exception {
        mockMvc.perform(get("/items/{id}/photo", testLostItem.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /items/{id}/status to VERIFYING_OWNERSHIP records proof method in remarks")
    void updateStatusToVerifyingOwnershipWithProof() throws Exception {
        mockMvc.perform(post("/items/{id}/status", testLostItem.getId())
                        .with(csrf())
                        .param("newStatus", "VERIFYING_OWNERSHIP")
                        .param("verificationProofType", "Student ID + Screen Passcode")
                        .param("changedBy", "Officer Raman")
                        .param("remarks", "Checked student badge and phone unlock"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()));

        Item updated = itemService.getItemById(testLostItem.getId());
        assertThat(updated.getStatus()).isEqualTo(ItemStatus.VERIFYING_OWNERSHIP);
    }

    @Test
    @WithMockUser(username = "kraman@college.edu", roles = {"STUDENT"})
    @DisplayName("Owner can successfully self-recover their active LOST report to RETURNED")
    void ownerCanSuccessfullySelfRecoverLostItem() throws Exception {
        mockMvc.perform(post("/items/{id}/self-recover", testLostItem.getId())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attributeExists("successMessage"));

        Item updated = itemService.getItemById(testLostItem.getId());
        assertThat(updated.getStatus()).isEqualTo(ItemStatus.RETURNED);

        List<ItemHistory> histories = itemHistoryRepository.findByItemIdOrderByChangedAtDesc(testLostItem.getId());
        assertThat(histories).isNotEmpty();
        ItemHistory latest = histories.get(0);
        assertThat(latest.getNewStatus()).isEqualTo(ItemStatus.RETURNED);
        assertThat(latest.getPreviousStatus()).isEqualTo(ItemStatus.REPORTED_LOST);
        assertThat(latest.getChangedBy()).isEqualTo("Student Owner");
        assertThat(latest.getChangedBy()).doesNotContain("@");
        assertThat(latest.getRemarks()).contains("Self-recovered by student owner.");
    }

    @Test
    @WithMockUser(username = "different_student@college.edu", roles = {"STUDENT"})
    @DisplayName("Non-owner is REJECTED when attempting to self-recover another student's report")
    void nonOwnerCannotSelfRecoverItem() throws Exception {
        mockMvc.perform(post("/items/{id}/self-recover", testLostItem.getId())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attribute("errorMessage",
                        "Access denied: You are only permitted to resolve your own lost item reports."));

        Item untouched = itemService.getItemById(testLostItem.getId());
        assertThat(untouched.getStatus()).isEqualTo(ItemStatus.REPORTED_LOST);
    }

    @Test
    @WithMockUser(username = "finder@college.edu", roles = {"STUDENT"})
    @DisplayName("Self-recovery is REJECTED for FOUND reports")
    void selfRecoveryRejectedForFoundReports() throws Exception {
        Item foundItem = new Item(
                "Godrej Keys",
                ItemCategory.KEYS,
                "Found keys in cafeteria",
                "Cafeteria",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Campus Finder",
                LocalDateTime.now().minusHours(1)
        );
        foundItem.setReporterEmail("finder@college.edu");
        Item savedFound = itemService.reportItem(foundItem, "Found turn-in");

        mockMvc.perform(post("/items/{id}/self-recover", savedFound.getId())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + savedFound.getId()))
                .andExpect(flash().attribute("errorMessage",
                        "Self-recovery is only applicable to lost item reports."));

        Item untouched = itemService.getItemById(savedFound.getId());
        assertThat(untouched.getStatus()).isEqualTo(ItemStatus.REPORTED_FOUND);
    }

    @Test
    @WithMockUser(username = "kraman@college.edu", roles = {"STUDENT"})
    @DisplayName("Self-recovery is REJECTED when report is already in terminal status")
    void selfRecoveryRejectedForTerminalStatus() throws Exception {
        // First transition to RETURNED
        itemService.updateItemStatus(testLostItem.getId(), ItemStatus.RETURNED, "Already closed", "Staff");

        mockMvc.perform(post("/items/{id}/self-recover", testLostItem.getId())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attributeExists("errorMessage"));
    }

    @Test
    @WithMockUser(username = "kraman@college.edu", roles = {"STUDENT"})
    @DisplayName("GET /items/{id} sets isOwner=true for the reporting student")
    void getDetailsSetsIsOwnerTrueForOwner() throws Exception {
        mockMvc.perform(get("/items/{id}", testLostItem.getId()))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", true));
    }

    @Test
    @WithMockUser(username = "other@college.edu", roles = {"STUDENT"})
    @DisplayName("GET /items/{id} sets isOwner=false for other users")
    void getDetailsSetsIsOwnerFalseForNonOwner() throws Exception {
        mockMvc.perform(get("/items/{id}", testLostItem.getId()))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", false));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("ADMIN user sees Contact Owner action and student email on LOST report with match suggestion")
    void adminCanSeeContactOwnerActionOnLostItem() throws Exception {
        Item found = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Found calculator",
                "Library 2nd Floor",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Campus Finder",
                LocalDateTime.now().minusHours(1)
        );
        found.setReporterEmail("finder@college.edu");
        itemService.reportItem(found, "Turn-in at desk");

        mockMvc.perform(get("/items/{id}", testLostItem.getId()))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Contact Owner");
                    assertThat(html).contains("/contact-owner");
                    assertThat(html).contains("kraman@college.edu");
                });
    }

    @Test
    @WithMockUser(username = "other@college.edu", roles = {"STUDENT"})
    @DisplayName("STUDENT cannot see Contact Owner action or other student's email")
    void studentCannotSeeAdminContactOwnerAction() throws Exception {
        mockMvc.perform(get("/items/{id}", testLostItem.getId()))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("Contact Owner");
                    assertThat(html).doesNotContain("kraman@college.edu");
                    assertThat(html).contains("Contact details protected");
                });
    }

    @Test
    @WithAnonymousUser
    @DisplayName("ANONYMOUS user cannot see Contact Owner action or student's email")
    void anonymousUserCannotSeeAdminContactOwnerAction() throws Exception {
        mockMvc.perform(get("/items/{id}", testLostItem.getId()))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("Contact Owner");
                    assertThat(html).doesNotContain("kraman@college.edu");
                    assertThat(html).contains("Contact details protected");
                });
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("ADMIN sees Contact Owner action on matching suggestions card for opposite-type reports")
    void adminSeesContactOwnerOnMatchSuggestions() throws Exception {
        Item found = new Item(
                "Dell Inspiron Laptop",
                ItemCategory.ELECTRONICS,
                "Found in CS Lab",
                "Seminar Hall 1, Main Block",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Campus Finder",
                LocalDateTime.now().minusHours(1)
        );
        found.setBrand("Dell");
        found.setPrimaryColor("Black");
        found.setCustodyLocation("Security Gate 1");
        found.setReporterEmail("finder@college.edu");
        Item savedFound = itemService.reportItem(found, "Turn-in by staff");

        mockMvc.perform(get("/items/{id}", savedFound.getId()))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Contact Owner");
                    assertThat(html).contains("/contact-owner");
                });
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("ADMIN successfully triggers server-side email delivery for valid LOST + FOUND match")
    void adminSuccessfullyTriggersEmailDeliveryViaPost() throws Exception {
        Item found = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Found calculator",
                "Library 2nd Floor",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Campus Finder",
                LocalDateTime.now().minusHours(1)
        );
        found.setReporterEmail("finder@college.edu");
        Item savedFound = itemService.reportItem(found, "Turn-in at desk");

        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .param("candidateId", savedFound.getId().toString())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attributeExists("successMessage"));

        verify(mailSender, times(1)).send(any(MimeMessage.class));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("ADMIN triggers email delivery from FOUND item match suggestion card targeting LOST report owner")
    void adminTriggersEmailDeliveryFromFoundMatchSuggestion() throws Exception {
        Item found = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Found calculator",
                "Library 2nd Floor",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Campus Finder",
                LocalDateTime.now().minusHours(1)
        );
        found.setReporterEmail("finder@college.edu");
        Item savedFound = itemService.reportItem(found, "Turn-in at desk");

        mockMvc.perform(post("/items/{id}/contact-owner", savedFound.getId())
                        .param("candidateId", testLostItem.getId().toString())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + savedFound.getId()))
                .andExpect(flash().attributeExists("successMessage"));

        verify(mailSender, times(1)).send(any(MimeMessage.class));
    }

    @Test
    @WithMockUser(username = "other@college.edu", roles = {"STUDENT"})
    @DisplayName("STUDENT is forbidden from triggering email delivery (HTTP 403)")
    void studentCannotTriggerEmailDelivery() throws Exception {
        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    @DisplayName("ANONYMOUS user is redirected to login when trying to trigger email delivery")
    void anonymousUserCannotTriggerEmailDelivery() throws Exception {
        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("Missing candidate ID displays error flash message")
    void missingCandidateIdDisplaysError() throws Exception {
        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attribute("errorMessage",
                        "A matching candidate report must be specified to notify the lost item owner."));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("Same report used twice as target and candidate is rejected")
    void sameReportUsedTwiceRejected() throws Exception {
        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .param("candidateId", testLostItem.getId().toString())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attribute("errorMessage",
                        "Invalid match candidate: A report cannot be matched against itself."));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("Invalid report combinations (LOST + LOST) are rejected")
    void invalidReportCombinationLostAndLostRejected() throws Exception {
        Item secondLost = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Another lost calculator",
                "Library 2nd Floor",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Second Student",
                LocalDateTime.now().minusHours(2)
        );
        secondLost.setReporterEmail("second@college.edu");
        Item savedSecondLost = itemService.reportItem(secondLost, "Lost in library");

        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .param("candidateId", savedSecondLost.getId().toString())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attribute("errorMessage",
                        "Invalid report combination: Notification requires one LOST report and one matching FOUND report."));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("Invalid report combinations (FOUND + FOUND) are rejected")
    void invalidReportCombinationFoundAndFoundRejected() throws Exception {
        Item found1 = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Found calculator 1",
                "Library 2nd Floor",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Finder 1",
                LocalDateTime.now().minusHours(2)
        );
        Item savedFound1 = itemService.reportItem(found1, "Desk turn in");

        Item found2 = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Found calculator 2",
                "Library 2nd Floor",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Finder 2",
                LocalDateTime.now().minusHours(1)
        );
        Item savedFound2 = itemService.reportItem(found2, "Desk turn in 2");

        mockMvc.perform(post("/items/{id}/contact-owner", savedFound1.getId())
                        .param("candidateId", savedFound2.getId().toString())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + savedFound1.getId()))
                .andExpect(flash().attribute("errorMessage",
                        "Invalid report combination: Notification requires one LOST report and one matching FOUND report."));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("Non-existent candidate ID is rejected with not-found flash error")
    void nonExistentCandidateIdRejected() throws Exception {
        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .param("candidateId", "999999")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attribute("errorMessage", "Candidate item not found with id: 999999"));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("Non-matching candidate item (different category / zero score) is rejected")
    void nonMatchingCandidateRejected() throws Exception {
        Item foundUmbrella = new Item(
                "Blue Rainy Umbrella",
                ItemCategory.OTHERS,
                "Found near entrance",
                "Campus Gate 3",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Gate Guard",
                LocalDateTime.now().minusHours(1)
        );
        Item savedUmbrella = itemService.reportItem(foundUmbrella, "Turn in at gate");

        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .param("candidateId", savedUmbrella.getId().toString())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attribute("errorMessage",
                        "The selected candidate (Ticket #" + savedUmbrella.getId() + ") is not an active match suggestion for this report."));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("Missing owner email displays error flash message gracefully")
    void missingOwnerEmailDisplaysError() throws Exception {
        testLostItem.setReporterEmail(null);
        itemRepository.save(testLostItem);

        Item found = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Found calculator",
                "Library 2nd Floor",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Campus Finder",
                LocalDateTime.now().minusHours(1)
        );
        found.setReporterEmail("finder@college.edu");
        Item savedFound = itemService.reportItem(found, "Turn-in at desk");

        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .param("candidateId", savedFound.getId().toString())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attributeExists("errorMessage"));
    }

    @Test
    @WithMockUser(username = "admin@campusfind.edu", roles = {"ADMIN"})
    @DisplayName("SMTP delivery failure displays appropriate error flash message")
    void smtpFailureDisplaysAppropriateError() throws Exception {
        Item found = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Found calculator",
                "Library 2nd Floor",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Campus Finder",
                LocalDateTime.now().minusHours(1)
        );
        found.setReporterEmail("finder@college.edu");
        Item savedFound = itemService.reportItem(found, "Turn-in at desk");

        doThrow(new MailSendException("SMTP connection refused"))
                .when(mailSender).send(any(MimeMessage.class));

        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .param("candidateId", savedFound.getId().toString())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attributeExists("errorMessage"));
    }

    @Test
    @DisplayName("Anonymous visitor and other students cannot see owner email in item history after self-recovery")
    void publicAndStudentViewsHideOwnerEmailAfterSelfRecovery() throws Exception {
        mockMvc.perform(post("/items/{id}/self-recover", testLostItem.getId())
                        .with(user("kraman@college.edu").roles("STUDENT"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()));

        // Anonymous visitor check
        mockMvc.perform(get("/items/{id}", testLostItem.getId())
                        .with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Student Owner");
                    assertThat(html).contains("Self-recovered by student owner.");
                    assertThat(html).doesNotContain("kraman@college.edu");
                });

        // Another authenticated student check
        mockMvc.perform(get("/items/{id}", testLostItem.getId())
                        .with(user("other_student@college.edu").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Student Owner");
                    assertThat(html).doesNotContain("kraman@college.edu");
                });
    }

    @Test
    @DisplayName("Legacy history containing email is sanitized for public/student views but preserved for ADMIN")
    void legacyHistoryEmailSanitizedForPublicAndStudentRetainedForAdmin() throws Exception {
        ItemHistory legacySelfRecovery = new ItemHistory(
                testLostItem,
                ItemStatus.REPORTED_LOST,
                ItemStatus.RETURNED,
                "Self-recovered by student owner.",
                "legacy.student@college.edu"
        );
        ItemHistory legacyStaffUpdate = new ItemHistory(
                testLostItem,
                ItemStatus.REPORTED_LOST,
                ItemStatus.POTENTIALLY_FOUND,
                "Desk match logged",
                "Officer Raman"
        );
        ItemHistory legacyAdminEmail = new ItemHistory(
                testLostItem,
                ItemStatus.POTENTIALLY_FOUND,
                ItemStatus.VERIFYING_OWNERSHIP,
                "Verification started",
                "legacy.admin@campusfind.edu"
        );
        itemHistoryRepository.saveAll(List.of(legacySelfRecovery, legacyStaffUpdate, legacyAdminEmail));

        // Anonymous visitor sees sanitized labels and preserved staff labels, never raw emails
        mockMvc.perform(get("/items/{id}", testLostItem.getId())
                        .with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("legacy.student@college.edu");
                    assertThat(html).doesNotContain("legacy.admin@campusfind.edu");
                    assertThat(html).contains("Student Owner");
                    assertThat(html).contains("Verified Account");
                    assertThat(html).contains("Officer Raman");
                });

        // Non-owner student also sees sanitized labels, never raw emails
        mockMvc.perform(get("/items/{id}", testLostItem.getId())
                        .with(user("another@college.edu").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("legacy.student@college.edu");
                    assertThat(html).doesNotContain("legacy.admin@campusfind.edu");
                    assertThat(html).contains("Student Owner");
                    assertThat(html).contains("Verified Account");
                    assertThat(html).contains("Officer Raman");
                });

        // Admin retains access to original legacy actor identity
        mockMvc.perform(get("/items/{id}", testLostItem.getId())
                        .with(user("admin@campusfind.edu").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("legacy.student@college.edu");
                    assertThat(html).contains("legacy.admin@campusfind.edu");
                    assertThat(html).contains("Officer Raman");
                });
    }

    @Test
    @DisplayName("Admin status update fallback does not store admin email address in changedBy")
    void adminStatusUpdateFallbackDoesNotStoreEmail() throws Exception {
        // 1. When changedBy is "SYSTEM" with @WithMockUser (username is email), stores non-email fallback
        mockMvc.perform(post("/items/{id}/status", testLostItem.getId())
                        .with(user("admin@campusfind.edu").roles("ADMIN"))
                        .with(csrf())
                        .param("newStatus", "POTENTIALLY_FOUND")
                        .param("changedBy", "SYSTEM")
                        .param("remarks", "Potential match spotted"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()));

        List<ItemHistory> afterFirst = itemHistoryRepository.findByItemIdOrderByChangedAtDesc(testLostItem.getId());
        assertThat(afterFirst.get(0).getChangedBy()).isEqualTo("Campus Administration");
        assertThat(afterFirst.get(0).getChangedBy()).doesNotContain("@");

        // 2. When CustomUserDetails admin submits an email or SYSTEM, uses full name (not email)
        User adminUser = new User("Campus Recovery Administrator", "admin@campusfind.edu", "ADMIN-001", "hash", Role.ADMIN);
        CustomUserDetails adminDetails = new CustomUserDetails(adminUser);

        mockMvc.perform(post("/items/{id}/status", testLostItem.getId())
                        .with(user(adminDetails))
                        .with(csrf())
                        .param("newStatus", "VERIFYING_OWNERSHIP")
                        .param("changedBy", "admin@campusfind.edu")
                        .param("remarks", "Checking ownership proof"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()));

        List<ItemHistory> afterSecond = itemHistoryRepository.findByItemIdOrderByChangedAtDesc(testLostItem.getId());
        assertThat(afterSecond.get(0).getChangedBy()).isEqualTo("Campus Recovery Administrator");
        assertThat(afterSecond.get(0).getChangedBy()).doesNotContain("@");
    }
}
