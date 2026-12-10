package com.campusfind.controller;

import com.campusfind.dto.CatalogItemView;
import com.campusfind.dto.OwnerHistoryView;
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
import org.springframework.beans.factory.annotation.Value;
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
import static org.hamcrest.Matchers.containsString;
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

    @Autowired
    private UserRepository userRepository;

    @MockBean
    private JavaMailSender mailSender;

    @Value("${app.upload.dir}")
    private String uploadDir;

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
        byte[] pngBytes = validTestPngBytes();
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
        byte[] pngBytes = validTestPngBytes();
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
    @DisplayName("Owner can successfully self-recover their active linked LOST report to RETURNED")
    void ownerCanSuccessfullySelfRecoverLostItem() throws Exception {
        User owner = ensureUser("K. Raman", "kraman.linked@college.edu", "KR001", Role.STUDENT);
        CustomUserDetails ownerDetails = new CustomUserDetails(owner);

        Item linkedLost = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Casio scientific calculator with grey cover",
                "Library 2nd Floor",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                owner.getFullName(),
                LocalDateTime.now().minusHours(2)
        );
        linkedLost.setReporter(owner);
        linkedLost.setReporterEmail(owner.getEmail());
        Item savedLost = itemService.reportItem(linkedLost, "Initial lost registration", owner.getFullName());

        mockMvc.perform(post("/items/{id}/self-recover", savedLost.getId())
                        .with(user(ownerDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + savedLost.getId()))
                .andExpect(flash().attributeExists("successMessage"));

        Item updated = itemService.getItemById(savedLost.getId());
        assertThat(updated.getStatus()).isEqualTo(ItemStatus.RETURNED);

        List<ItemHistory> histories = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(savedLost.getId());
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
    @DisplayName("Self-recovery is REJECTED for FOUND reports")
    void selfRecoveryRejectedForFoundReports() throws Exception {
        User finder = ensureUser("Campus Finder", "finder.linked@college.edu", "FD001", Role.STUDENT);
        CustomUserDetails finderDetails = new CustomUserDetails(finder);

        Item foundItem = new Item(
                "Godrej Keys",
                ItemCategory.KEYS,
                "Found keys in cafeteria",
                "Cafeteria",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                finder.getFullName(),
                LocalDateTime.now().minusHours(1)
        );
        foundItem.setReporter(finder);
        foundItem.setReporterEmail(finder.getEmail());
        Item savedFound = itemService.reportItem(foundItem, "Found turn-in", finder.getFullName());

        mockMvc.perform(post("/items/{id}/self-recover", savedFound.getId())
                        .with(user(finderDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + savedFound.getId()))
                .andExpect(flash().attribute("errorMessage",
                        "Self-recovery is only applicable to lost item reports."));

        Item untouched = itemService.getItemById(savedFound.getId());
        assertThat(untouched.getStatus()).isEqualTo(ItemStatus.REPORTED_FOUND);
    }

    @Test
    @DisplayName("Self-recovery is REJECTED when report is already in terminal status")
    void selfRecoveryRejectedForTerminalStatus() throws Exception {
        User owner = ensureUser("K. Raman", "kraman.terminal@college.edu", "KR002", Role.STUDENT);
        CustomUserDetails ownerDetails = new CustomUserDetails(owner);

        Item linkedLost = new Item(
                "Terminal Calculator",
                ItemCategory.ELECTRONICS,
                "Casio calculator",
                "Library 2nd Floor",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                owner.getFullName(),
                LocalDateTime.now().minusHours(2)
        );
        linkedLost.setReporter(owner);
        linkedLost.setReporterEmail(owner.getEmail());
        Item savedLost = itemService.reportItem(linkedLost, "Initial report", owner.getFullName());

        // First transition to RETURNED
        itemService.updateItemStatus(savedLost.getId(), ItemStatus.RETURNED, "Already closed", "Staff");

        mockMvc.perform(post("/items/{id}/self-recover", savedLost.getId())
                        .with(user(ownerDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + savedLost.getId()))
                .andExpect(flash().attributeExists("errorMessage"));
    }

    @Test
    @DisplayName("GET /items/{id} sets isOwner=true for the linked reporting student")
    void getDetailsSetsIsOwnerTrueForOwner() throws Exception {
        User owner = ensureUser("K. Raman", "kraman.owner@college.edu", "KR003", Role.STUDENT);
        CustomUserDetails ownerDetails = new CustomUserDetails(owner);

        Item linkedLost = new Item(
                "Owner Detail Calculator",
                ItemCategory.ELECTRONICS,
                "Casio calculator",
                "Library 2nd Floor",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                owner.getFullName(),
                LocalDateTime.now().minusHours(2)
        );
        linkedLost.setReporter(owner);
        linkedLost.setReporterEmail(owner.getEmail());
        Item savedLost = itemService.reportItem(linkedLost, "Initial report", owner.getFullName());

        mockMvc.perform(get("/items/{id}", savedLost.getId()).with(user(ownerDetails)))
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
    @DisplayName("ANONYMOUS user requesting GET /items/{id} is redirected to login")
    void anonymousUserCannotSeeAdminContactOwnerAction() throws Exception {
        mockMvc.perform(get("/items/{id}", testLostItem.getId()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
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
    @DisplayName("Anonymous visitor and other students cannot see owner email or history remarks after self-recovery")
    void publicAndStudentViewsHideOwnerEmailAfterSelfRecovery() throws Exception {
        User owner = ensureUser("K. Raman", "kraman.recovery@college.edu", "KR004", Role.STUDENT);
        CustomUserDetails ownerDetails = new CustomUserDetails(owner);

        Item linkedLost = new Item(
                "Recovery Privacy Calculator",
                ItemCategory.ELECTRONICS,
                "Private Casio serial #XYZ",
                "Library 2nd Floor",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                owner.getFullName(),
                LocalDateTime.now().minusHours(2)
        );
        linkedLost.setReporter(owner);
        linkedLost.setReporterEmail(owner.getEmail());
        Item savedLost = itemService.reportItem(linkedLost, "Initial private remark", owner.getFullName());

        mockMvc.perform(post("/items/{id}/self-recover", savedLost.getId())
                        .with(user(ownerDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + savedLost.getId()));

        // Anonymous visitor check: blocked and redirected to /login
        mockMvc.perform(get("/items/{id}", savedLost.getId())
                        .with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        // Another authenticated student check: history remarks and personal email/name are hidden
        mockMvc.perform(get("/items/{id}", savedLost.getId())
                        .with(user("other_student@college.edu").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("kraman.recovery@college.edu");
                    assertThat(html).doesNotContain("Self-recovered by student owner.");
                    assertThat(html).doesNotContain("Initial private remark");
                    assertThat(html).doesNotContain("K. Raman");
                });
    }

    @Test
    @DisplayName("Item history and legacy actor identities are hidden from public/non-owner students but retained for ADMIN")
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

        // Anonymous visitor is redirected to /login
        mockMvc.perform(get("/items/{id}", testLostItem.getId())
                        .with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        // Non-owner student also sees no internal history, remarks, or legacy identities
        mockMvc.perform(get("/items/{id}", testLostItem.getId())
                        .with(user("another@college.edu").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    List<ItemHistory> histories = (List<ItemHistory>) result.getModelAndView().getModel().get("histories");
                    assertThat(histories).isEmpty();
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("legacy.student@college.edu");
                    assertThat(html).doesNotContain("legacy.admin@campusfind.edu");
                    assertThat(html).doesNotContain("Officer Raman");
                    assertThat(html).doesNotContain("Desk match logged");
                    assertThat(html).doesNotContain("Verification started");
                });

        // Admin retains access to original legacy actor identity and history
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

        List<ItemHistory> afterFirst = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(testLostItem.getId());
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

        List<ItemHistory> afterSecond = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(testLostItem.getId());
        assertThat(afterSecond.get(0).getChangedBy()).isEqualTo("Campus Recovery Administrator");
        assertThat(afterSecond.get(0).getChangedBy()).doesNotContain("@");
    }

    private User ensureUser(String fullName, String email, String staffOrStudentId, Role role) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseGet(() -> userRepository.save(new User(fullName, email, staffOrStudentId, "encoded-hash", role)));
    }

    @Test
    @DisplayName("SEC-02: Student LOST submission ignores forged email/name, links User FK, and records student full name in history")
    void studentLostSubmissionIgnoresForgedIdentityAndLinksUserFk() throws Exception {
        User studentA = ensureUser("Ananya Sharma", "ananya.sec02@college.edu", "CS2026A", Role.STUDENT);
        ensureUser("Vikram Rao", "vikram.sec02@college.edu", "CS2026B", Role.STUDENT);
        CustomUserDetails studentADetails = new CustomUserDetails(studentA);

        // UI renders student's own name & email as read-only
        mockMvc.perform(get("/items/report/lost").with(user(studentADetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Ananya Sharma");
                    assertThat(html).contains("ananya.sec02@college.edu");
                    assertThat(html).contains("readonly");
                });

        // Forged name & email submitted in POST must be ignored
        mockMvc.perform(post("/items/report/lost")
                        .with(user(studentADetails))
                        .with(csrf())
                        .param("title", "Student A Blue Hoodie")
                        .param("category", "CLOTHING_ACCESSORIES")
                        .param("description", "Navy blue pullover left in lecture hall")
                        .param("location", "Lecture Hall 3")
                        .param("reporterName", "Officer Forged")
                        .param("reporterEmail", "vikram.sec02@college.edu")
                        .param("reporterPhone", "9876501234")
                        .param("dateEvent", LocalDateTime.now().minusHours(2).toString().substring(0, 16))
                        .param("initialRemarks", "Left after morning class"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        Item saved = itemRepository.findAll().stream()
                .filter(i -> "Student A Blue Hoodie".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();
        Item reloaded = itemService.getItemById(saved.getId());

        assertThat(reloaded.getReporter()).isNotNull();
        assertThat(reloaded.getReporter().getId()).isEqualTo(studentA.getId());
        assertThat(reloaded.getReporterEmail()).isEqualTo("ananya.sec02@college.edu");
        assertThat(reloaded.getReporterName()).isEqualTo("Ananya Sharma");
        assertThat(reloaded.getReporterPhone()).isEqualTo("9876501234");

        List<ItemHistory> histories = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(saved.getId());
        assertThat(histories).hasSize(1);
        assertThat(histories.get(0).getChangedBy()).isEqualTo("Ananya Sharma");

        // Omitting reporterName & sending malformed email from tampered client still succeeds using verified account
        mockMvc.perform(post("/items/report/lost")
                        .with(user(studentADetails))
                        .with(csrf())
                        .param("title", "Student A Tampered Payload Notebook")
                        .param("category", "BOOKS_STATIONERY")
                        .param("description", "Spiral notebook")
                        .param("location", "Block B")
                        .param("reporterEmail", "not-an-email")
                        .param("dateEvent", LocalDateTime.now().minusHours(1).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        Item tamperedSaved = itemRepository.findAll().stream()
                .filter(i -> "Student A Tampered Payload Notebook".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();
        Item tamperedReloaded = itemService.getItemById(tamperedSaved.getId());
        assertThat(tamperedReloaded.getReporter().getId()).isEqualTo(studentA.getId());
        assertThat(tamperedReloaded.getReporterEmail()).isEqualTo("ananya.sec02@college.edu");
        assertThat(tamperedReloaded.getReporterName()).isEqualTo("Ananya Sharma");
    }

    @Test
    @DisplayName("SEC-02: Student FOUND submission ignores forged email/name, links User FK, and records student full name in history")
    void studentFoundSubmissionIgnoresForgedIdentityAndLinksUserFk() throws Exception {
        User studentA = ensureUser("Ananya Sharma", "ananya.sec02@college.edu", "CS2026A", Role.STUDENT);
        ensureUser("Vikram Rao", "vikram.sec02@college.edu", "CS2026B", Role.STUDENT);
        CustomUserDetails studentADetails = new CustomUserDetails(studentA);

        mockMvc.perform(get("/items/report/found").with(user(studentADetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Ananya Sharma");
                    assertThat(html).contains("ananya.sec02@college.edu");
                    assertThat(html).contains("readonly");
                });

        mockMvc.perform(post("/items/report/found")
                        .with(user(studentADetails))
                        .with(csrf())
                        .param("title", "Found Silver Pen Drive 64GB")
                        .param("category", "ELECTRONICS")
                        .param("description", "SanDisk metal USB drive found near printer")
                        .param("location", "CS Lab 2")
                        .param("custodyLocation", "Handing to Security Desk")
                        .param("reporterName", "Chief Security Forged")
                        .param("reporterEmail", "vikram.sec02@college.edu")
                        .param("dateEvent", LocalDateTime.now().minusHours(1).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        Item saved = itemRepository.findAll().stream()
                .filter(i -> "Found Silver Pen Drive 64GB".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();
        Item reloaded = itemService.getItemById(saved.getId());

        assertThat(reloaded.getReporter()).isNotNull();
        assertThat(reloaded.getReporter().getId()).isEqualTo(studentA.getId());
        assertThat(reloaded.getReporterEmail()).isEqualTo("ananya.sec02@college.edu");
        assertThat(reloaded.getReporterName()).isEqualTo("Ananya Sharma");

        List<ItemHistory> histories = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(saved.getId());
        assertThat(histories).hasSize(1);
        assertThat(histories.get(0).getChangedBy()).isEqualTo("Ananya Sharma");
    }

    @Test
    @DisplayName("SEC-02: Student B cannot claim, self-recover, or receive owner mail for Student A's report even with email mismatch")
    void studentBCannotClaimStudentAReportViaForgedOrMismatchingEmail() throws Exception {
        User studentA = ensureUser("Ananya Sharma", "ananya.sec02@college.edu", "CS2026A", Role.STUDENT);
        User studentB = ensureUser("Vikram Rao", "vikram.sec02@college.edu", "CS2026B", Role.STUDENT);
        CustomUserDetails studentADetails = new CustomUserDetails(studentA);
        CustomUserDetails studentBDetails = new CustomUserDetails(studentB);

        // Student A submits LOST item attempting to spoof Student B's email
        mockMvc.perform(post("/items/report/lost")
                        .with(user(studentADetails))
                        .with(csrf())
                        .param("title", "Dell Inspiron 14 Laptop")
                        .param("category", "ELECTRONICS")
                        .param("description", "Silver laptop in black sleeve")
                        .param("location", "Library 2nd Floor")
                        .param("reporterName", "Vikram Rao")
                        .param("reporterEmail", "vikram.sec02@college.edu")
                        .param("dateEvent", LocalDateTime.now().minusHours(2).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection());

        Item studentALost = itemRepository.findAll().stream()
                .filter(i -> "Dell Inspiron 14 Laptop".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();

        // Matching FOUND report for contact-owner test
        Item foundMatch = new Item(
                "Dell Inspiron 14 Laptop",
                ItemCategory.ELECTRONICS,
                "Silver laptop turned in from Library 2nd Floor",
                "Library 2nd Floor",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Desk Officer",
                LocalDateTime.now().minusHours(1)
        );
        Item savedFoundMatch = itemService.reportItem(foundMatch, "Turned in", "Campus Recovery Administrator");

        // Student B does NOT own Student A's report
        mockMvc.perform(get("/items/{id}", studentALost.getId()).with(user(studentBDetails)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", false));

        mockMvc.perform(post("/items/{id}/self-recover", studentALost.getId())
                        .with(user(studentBDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage",
                        "Access denied: You are only permitted to resolve your own lost item reports."));
        assertThat(itemService.getItemById(studentALost.getId()).getStatus()).isEqualTo(ItemStatus.REPORTED_LOST);

        // Even if DB column reporterEmail differed while reporter FK is studentA, FK ID governs ownership & email
        studentALost.setReporterEmail("vikram.sec02@college.edu");
        itemRepository.save(studentALost);

        mockMvc.perform(get("/items/{id}", studentALost.getId()).with(user(studentBDetails)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", false));
        mockMvc.perform(get("/items/{id}", studentALost.getId()).with(user(studentADetails)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", true));
        mockMvc.perform(post("/items/{id}/self-recover", studentALost.getId())
                        .with(user(studentBDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage",
                        "Access denied: You are only permitted to resolve your own lost item reports."));

        // Admin contact-owner routes email to Student A's linked account email, not Student B
        mockMvc.perform(post("/items/{id}/contact-owner", studentALost.getId())
                        .with(user("admin@campusfind.edu").roles("ADMIN"))
                        .with(csrf())
                        .param("candidateId", savedFoundMatch.getId().toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        var captor = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(1)).send(captor.capture());
        assertThat(captor.getValue().getAllRecipients()[0].toString()).isEqualTo("ananya.sec02@college.edu");
    }

    @Test
    @DisplayName("SEC-02: Admin unidentified walk-in FOUND intake leaves reporter FK & email null and uses staff actor")
    void adminUnidentifiedWalkInFoundIntakeLeavesOwnerNullAndRecordsStaffActor() throws Exception {
        User adminUser = ensureUser("Campus Recovery Administrator", "admin.sec02@campusfind.edu", "ADMIN-002", Role.ADMIN);
        CustomUserDetails adminDetails = new CustomUserDetails(adminUser);

        // GET form for admin should not pre-fill admin's own email
        mockMvc.perform(get("/items/report/found").with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    var form = (com.campusfind.dto.ItemReportForm) result.getModelAndView().getModel().get("itemForm");
                    assertThat(form.getReporterEmail()).isNull();
                    assertThat(form.getReporterName()).isNull();
                });

        mockMvc.perform(post("/items/report/found")
                        .with(user(adminDetails))
                        .with(csrf())
                        .param("title", "Unclaimed Hostel Key Bunch")
                        .param("category", "KEYS")
                        .param("description", "Two keys on a green tag")
                        .param("location", "Main Gate")
                        .param("custodyLocation", "Security Gate 1 Desk")
                        .param("reporterName", "Main Gate Security")
                        .param("reporterEmail", "   ")
                        .param("dateEvent", LocalDateTime.now().minusHours(1).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        Item saved = itemRepository.findAll().stream()
                .filter(i -> "Unclaimed Hostel Key Bunch".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();
        Item reloaded = itemService.getItemById(saved.getId());

        assertThat(reloaded.getReporter()).isNull();
        assertThat(reloaded.getReporterEmail()).isNull();
        assertThat(reloaded.getReporterName()).isEqualTo("Main Gate Security");

        List<ItemHistory> histories = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(saved.getId());
        assertThat(histories).hasSize(1);
        assertThat(histories.get(0).getChangedBy()).isEqualTo("Campus Recovery Administrator");
    }

    @Test
    @DisplayName("SEC-02: Admin on-behalf-of intake links registered student FK, leaves unregistered contact null, and records staff actor")
    void adminOnBehalfOfIntakeLinksRegisteredUserAndRecordsStaffActor() throws Exception {
        User adminUser = ensureUser("Campus Recovery Administrator", "admin.sec02@campusfind.edu", "ADMIN-002", Role.ADMIN);
        User studentA = ensureUser("Ananya Sharma", "ananya.sec02@college.edu", "CS2026A", Role.STUDENT);
        CustomUserDetails adminDetails = new CustomUserDetails(adminUser);
        CustomUserDetails studentADetails = new CustomUserDetails(studentA);

        // 1. Admin logs walk-in LOST report for registered student
        mockMvc.perform(post("/items/report/lost")
                        .with(user(adminDetails))
                        .with(csrf())
                        .param("title", "Walk-In Registered Student Watch")
                        .param("category", "OTHERS")
                        .param("description", "Black analog wristwatch")
                        .param("location", "Auditorium")
                        .param("reporterName", "Ananya (Walk-in Desk)")
                        .param("reporterEmail", "ANANYA.SEC02@college.edu")
                        .param("dateEvent", LocalDateTime.now().minusHours(3).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection());

        Item registeredWalkIn = itemRepository.findAll().stream()
                .filter(i -> "Walk-In Registered Student Watch".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();
        Item reloadedRegistered = itemService.getItemById(registeredWalkIn.getId());

        assertThat(reloadedRegistered.getReporter()).isNotNull();
        assertThat(reloadedRegistered.getReporter().getId()).isEqualTo(studentA.getId());
        assertThat(reloadedRegistered.getReporterEmail()).isEqualTo("ANANYA.SEC02@college.edu");
        assertThat(reloadedRegistered.getReporterName()).isEqualTo("Ananya (Walk-in Desk)");
        assertThat(itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(registeredWalkIn.getId()).get(0).getChangedBy())
                .isEqualTo("Campus Recovery Administrator");

        // Linked student owns the report logged on their behalf
        mockMvc.perform(get("/items/{id}", registeredWalkIn.getId()).with(user(studentADetails)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", true));

        // 2. Admin logs FOUND report for an unregistered external visitor email
        mockMvc.perform(post("/items/report/found")
                        .with(user(adminDetails))
                        .with(csrf())
                        .param("title", "External Visitor Umbrella")
                        .param("category", "CLOTHING_ACCESSORIES")
                        .param("description", "Red folding umbrella")
                        .param("location", "Admin Reception")
                        .param("custodyLocation", "Admin Block Reception")
                        .param("reporterName", "External Parent Finder")
                        .param("reporterEmail", "visitor.external@example.org")
                        .param("dateEvent", LocalDateTime.now().minusHours(1).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection());

        Item externalWalkIn = itemRepository.findAll().stream()
                .filter(i -> "External Visitor Umbrella".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();
        Item reloadedExternal = itemService.getItemById(externalWalkIn.getId());

        assertThat(reloadedExternal.getReporter()).isNull();
        assertThat(reloadedExternal.getReporterEmail()).isEqualTo("visitor.external@example.org");
        assertThat(reloadedExternal.getReporterName()).isEqualTo("External Parent Finder");
        assertThat(itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(externalWalkIn.getId()).get(0).getChangedBy())
                .isEqualTo("Campus Recovery Administrator");
    }

    @Test
    @DisplayName("CF-SEC-02: Legacy unlinked item denies automatic student claiming via email match while admin retains review and contact-owner")
    void legacyUnlinkedItemCompatibilityPreserved() throws Exception {
        User legacyOwner = ensureUser("K. Raman", "kraman@college.edu", "LEG001", Role.STUDENT);
        CustomUserDetails legacyDetails = new CustomUserDetails(legacyOwner);

        // testLostItem from setUpData has reporter == null and reporterEmail == "kraman@college.edu"
        assertThat(testLostItem.getReporter()).isNull();

        Item foundMatch = new Item(
                "Scientific Calculator fx-991EX",
                ItemCategory.ELECTRONICS,
                "Found Casio calculator with grey cover",
                "Library 2nd Floor",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Desk Staff",
                LocalDateTime.now().minusHours(1)
        );
        Item savedFound = itemService.reportItem(foundMatch, "Found in reading hall", "Campus Recovery Administrator");

        // Unlinked record must NOT automatically grant ownership to matching unverified email account
        mockMvc.perform(get("/items/{id}", testLostItem.getId()).with(user(legacyDetails)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", false));

        mockMvc.perform(post("/items/{id}/self-recover", testLostItem.getId())
                        .with(user(legacyDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage",
                        "Access denied: You are only permitted to resolve your own lost item reports."));
        assertThat(itemService.getItemById(testLostItem.getId()).getStatus()).isEqualTo(ItemStatus.REPORTED_LOST);

        // Admin retains access to review legacy unlinked item and contact owner using stored email
        mockMvc.perform(post("/items/{id}/contact-owner", testLostItem.getId())
                        .with(user("admin@campusfind.edu").roles("ADMIN"))
                        .with(csrf())
                        .param("candidateId", savedFound.getId().toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        var captor = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(1)).send(captor.capture());
        assertThat(captor.getValue().getAllRecipients()[0].toString()).isEqualTo("kraman@college.edu");
    }

    @Test
    @DisplayName("SEC-02 Auth: Authenticated student owning a linked report can self-recover it")
    void studentOwningLinkedReportCanSelfRecover() throws Exception {
        User studentOwner = ensureUser("Student Owner", "student.linked.recover@college.edu", "CS2026R", Role.STUDENT);
        CustomUserDetails studentDetails = new CustomUserDetails(studentOwner);

        Item linkedLost = new Item(
                "Linked Student Laptop Bag",
                ItemCategory.BAGS_WALLETS,
                "Black backpack left in seminar hall",
                "Seminar Hall 2",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                studentOwner.getFullName(),
                LocalDateTime.now().minusHours(2)
        );
        linkedLost.setReporter(studentOwner);
        linkedLost.setReporterEmail(studentOwner.getEmail());
        Item saved = itemService.reportItem(linkedLost, "Initial linked report", studentOwner.getFullName());

        mockMvc.perform(get("/items/{id}", saved.getId()).with(user(studentDetails)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", true));

        mockMvc.perform(post("/items/{id}/self-recover", saved.getId())
                        .with(user(studentDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + saved.getId()))
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(itemService.getItemById(saved.getId()).getStatus()).isEqualTo(ItemStatus.RETURNED);
        List<ItemHistory> histories = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(saved.getId());
        assertThat(histories).hasSize(2);
        assertThat(histories.get(0).getChangedBy()).isEqualTo("Student Owner");
    }

    @Test
    @DisplayName("SEC-02 Auth: Admin cannot self-recover or see isOwner=true even when linked as reporter")
    void adminCannotSelfRecoverOrReceiveIsOwnerOnLinkedReport() throws Exception {
        User adminUser = ensureUser("Campus Recovery Administrator", "admin.linked.auth@campusfind.edu", "ADMIN-AUTH-1", Role.ADMIN);
        CustomUserDetails adminDetails = new CustomUserDetails(adminUser);

        Item adminLinkedLost = new Item(
                "Admin Linked Umbrella",
                ItemCategory.CLOTHING_ACCESSORIES,
                "Dark grey umbrella",
                "Admin Block",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                adminUser.getFullName(),
                LocalDateTime.now().minusHours(2)
        );
        adminLinkedLost.setReporter(adminUser);
        adminLinkedLost.setReporterEmail(adminUser.getEmail());
        Item saved = itemService.reportItem(adminLinkedLost, "Initial linked report", adminUser.getFullName());

        mockMvc.perform(get("/items/{id}", saved.getId()).with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", false));

        mockMvc.perform(post("/items/{id}/self-recover", saved.getId())
                        .with(user(adminDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + saved.getId()))
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(itemService.getItemById(saved.getId()).getStatus()).isEqualTo(ItemStatus.REPORTED_LOST);
        assertThat(itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(saved.getId())).hasSize(1);
    }

    @Test
    @DisplayName("SEC-02 Auth: Admin cannot self-recover or see isOwner=true on legacy unlinked report with matching email")
    void adminCannotSelfRecoverOrReceiveIsOwnerOnLegacyEmailMatch() throws Exception {
        User adminUser = ensureUser("Campus Recovery Administrator", "admin.legacy.auth@campusfind.edu", "ADMIN-AUTH-2", Role.ADMIN);
        CustomUserDetails adminDetails = new CustomUserDetails(adminUser);

        Item legacyEmailMatched = new Item(
                "Legacy Email Matched Keychain",
                ItemCategory.KEYS,
                "Brass keyring near reception",
                "Main Reception",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Admin Reporter",
                LocalDateTime.now().minusHours(2)
        );
        legacyEmailMatched.setReporter(null);
        legacyEmailMatched.setReporterEmail(adminUser.getEmail());
        Item saved = itemService.reportItem(legacyEmailMatched, "Initial legacy report");

        mockMvc.perform(get("/items/{id}", saved.getId()).with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", false));

        mockMvc.perform(post("/items/{id}/self-recover", saved.getId())
                        .with(user(adminDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + saved.getId()))
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(itemService.getItemById(saved.getId()).getStatus()).isEqualTo(ItemStatus.REPORTED_LOST);
        assertThat(itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(saved.getId())).hasSize(1);
    }

    @Test
    @DisplayName("SEC-02 Auth: Anonymous user cannot self-recover and item status and history remain unchanged")
    void anonymousUserCannotSelfRecover() throws Exception {
        int initialHistoryCount = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(testLostItem.getId()).size();

        mockMvc.perform(post("/items/{id}/self-recover", testLostItem.getId())
                        .with(anonymous())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        assertThat(itemService.getItemById(testLostItem.getId()).getStatus()).isEqualTo(ItemStatus.REPORTED_LOST);
        assertThat(itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(testLostItem.getId()))
                .hasSize(initialHistoryCount);
    }

    @Test
    @DisplayName("CF-SEC-01 (Regression #1): Anonymous GET /items redirects to /login while non-owner STUDENT receives safe catalog fields without private keyword probing")
    void anonymousGetItemsDoesNotExposePrivateDetailsOrAllowPrivateKeywordProbing() throws Exception {
        User student = ensureUser("Meera Private", "meera.catalog@college.edu", "MC001", Role.STUDENT);
        User browsingStudent = ensureUser("Catalog Browser", "catalog.browser@college.edu", "MC002", Role.STUDENT);
        CustomUserDetails browserDetails = new CustomUserDetails(browsingStudent);
        Item secretFound = new Item(
                "Leather Laptop Sleeve belonging to Meera 9111222333",
                ItemCategory.BAGS_WALLETS,
                "Contains confidential serial TOKEN_PRIVATE_DESC_77",
                "Main Library 2nd Floor Counter 4",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Meera Private",
                LocalDateTime.now().minusHours(2)
        );
        secretFound.setReporter(student);
        secretFound.setReporterEmail("meera.catalog@college.edu");
        secretFound.setReporterPhone("9111222333");
        secretFound.setBrand("Targus");
        secretFound.setPrimaryColor("Burgundy");
        secretFound.setDistinguishingFeatures("Initials MP carved near zipper TOKEN_MARK_88");
        secretFound.setSpecificLocationDetails("Quiet Pod #9 Rear Table TOKEN_MICRO_99");
        secretFound.setCustodyLocation("Security Safe Room B");
        Item savedSecretFound = itemService.reportItem(secretFound, "Private intake note", student.getFullName());

        Item unmappedLocationItem = new Item(
                "John Doe Room 304 Keys +91-9887766554",
                ItemCategory.KEYS,
                "Private key tag",
                "Building 7 Room 304 Pickup Desk #2",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                student.getFullName(),
                LocalDateTime.now().minusHours(3)
        );
        unmappedLocationItem.setReporter(student);
        Item savedUnmapped = itemService.reportItem(unmappedLocationItem, "Private remark", student.getFullName());

        // Anonymous visitors are rejected from catalog and search
        mockMvc.perform(get("/items").with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
        mockMvc.perform(get("/items").param("keyword", "Library").with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        // Non-owner authenticated student receives safe catalog projection with no-store caching
        mockMvc.perform(get("/items").with(user(browserDetails)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var page = (org.springframework.data.domain.Page<CatalogItemView>) result.getModelAndView().getModel().get("itemsPage");
                    CatalogItemView libraryEntry = page.getContent().stream()
                            .filter(i -> i.getId().equals(savedSecretFound.getId()))
                            .findFirst()
                            .orElseThrow();
                    assertThat(libraryEntry.isFullDetailsVisible()).isFalse();
                    assertThat(libraryEntry.getTitle()).isEqualTo("Found Item - Bags & Wallets");
                    assertThat(libraryEntry.getLocation()).isEqualTo("Library Area");
                    assertThat(libraryEntry.getSafeSummary()).contains("Library Area");
                    assertThat(libraryEntry.getDescription()).isNull();
                    assertThat(libraryEntry.getBrand()).isNull();
                    assertThat(libraryEntry.getPrimaryColor()).isNull();
                    assertThat(libraryEntry.getCustodyLocation()).isNull();
                    assertThat(libraryEntry.getSpecificLocationDetails()).isNull();

                    CatalogItemView fallbackEntry = page.getContent().stream()
                            .filter(i -> i.getId().equals(savedUnmapped.getId()))
                            .findFirst()
                            .orElseThrow();
                    assertThat(fallbackEntry.getTitle()).isEqualTo("Lost Item - Keys");
                    assertThat(fallbackEntry.getLocation()).isEqualTo("Campus Grounds");

                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Found Item - Bags &amp; Wallets");
                    assertThat(html).contains("Library Area");
                    assertThat(html).contains("Campus Grounds");
                    assertThat(html).doesNotContain("Leather Laptop Sleeve");
                    assertThat(html).doesNotContain("2nd Floor");
                    assertThat(html).doesNotContain("Counter 4");
                    assertThat(html).doesNotContain("John Doe");
                    assertThat(html).doesNotContain("Building 7");
                    assertThat(html).doesNotContain("Room 304");
                    assertThat(html).doesNotContain("Pickup Desk #2");
                    assertThat(html).doesNotContain("9887766554");
                    assertThat(html).doesNotContain("Meera Private");
                    assertThat(html).doesNotContain("meera.catalog@college.edu");
                    assertThat(html).doesNotContain("9111222333");
                    assertThat(html).doesNotContain("TOKEN_PRIVATE_DESC_77");
                    assertThat(html).doesNotContain("TOKEN_MARK_88");
                    assertThat(html).doesNotContain("TOKEN_MICRO_99");
                    assertThat(html).doesNotContain("Security Safe Room B");
                    assertThat(html).doesNotContain("Distinct Marks");
                });

        // Raw user-entered title, exact room/counter, phone, and private fields must not be searchable via non-admin keyword probing
        for (String privateToken : List.of("TOKEN_PRIVATE_DESC_77", "TOKEN_MARK_88", "TOKEN_MICRO_99",
                "Leather Laptop Sleeve", "9111222333", "2nd Floor", "Room 304", "John Doe")) {
            mockMvc.perform(get("/items").param("keyword", privateToken).with(user(browserDetails)))
                    .andExpect(status().isOk())
                    .andExpect(result -> {
                        @SuppressWarnings("unchecked")
                        var page = (org.springframework.data.domain.Page<CatalogItemView>) result.getModelAndView().getModel().get("itemsPage");
                        assertThat(page.getTotalElements()).isZero();
                    });
        }

        // Generalized campus zone and category search remain functional for authenticated students
        mockMvc.perform(get("/items").param("keyword", "Library").with(user(browserDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var page = (org.springframework.data.domain.Page<CatalogItemView>) result.getModelAndView().getModel().get("itemsPage");
                    assertThat(page.getContent()).extracting(CatalogItemView::getId).contains(savedSecretFound.getId());
                });
    }

    @Test
    @DisplayName("CF-SEC-01 & CF-SEC-06 (Regression #2): Anonymous GET /items/{id} redirects to /login while non-owner STUDENT sees only safe summary without private fields, remarks, or matches")
    void anonymousGetItemDetailDoesNotExposePrivateInfoHistoryOrMatchCandidates() throws Exception {
        User lostStudent = ensureUser("Rohan Lost", "rohan.detail@college.edu", "RD001", Role.STUDENT);
        User browsingStudent = ensureUser("Detail Browser", "detail.browser@college.edu", "RD002", Role.STUDENT);
        CustomUserDetails browserDetails = new CustomUserDetails(browsingStudent);
        Item lost = new Item(
                "Matte Black Wireless Headphones of Rohan 9000011111",
                ItemCategory.ELECTRONICS,
                "Private headphone serial SECRET_DETAIL_DESC_12",
                "Engineering Auditorium Row G Seat 14",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                lostStudent.getFullName(),
                LocalDateTime.now().minusHours(2)
        );
        lost.setReporter(lostStudent);
        lost.setReporterEmail(lostStudent.getEmail());
        lost.setReporterPhone("9000011111");
        lost.setBrand("Sony");
        lost.setPrimaryColor("Matte Black");
        lost.setDistinguishingFeatures("Scratch on right hinge SECRET_MARK_34");
        lost.setSpecificLocationDetails("Seat Row G-14 SECRET_SPOT_56");
        Item savedLost = itemService.reportItem(lost, "Internal audit note SECRET_REMARK_78", lostStudent.getFullName());

        Item foundCandidate = new Item(
                "Matte Black Wireless Headphones",
                ItemCategory.ELECTRONICS,
                "Found matching headphones",
                "Engineering Auditorium",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Desk Staff Finder",
                LocalDateTime.now().minusHours(1)
        );
        foundCandidate.setBrand("Sony");
        foundCandidate.setPrimaryColor("Matte Black");
        foundCandidate.setCustodyLocation("Auditorium Security Desk #3");
        Item savedCandidate = itemService.reportItem(foundCandidate, "Found custody intake", "Staff Guard");

        // Anonymous GET /items/{id} is rejected cleanly
        mockMvc.perform(get("/items/{id}", savedLost.getId()).with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        // Non-owner authenticated student sees safe view only
        mockMvc.perform(get("/items/{id}", savedLost.getId()).with(user(browserDetails)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(model().attribute("isOwner", false))
                .andExpect(model().attribute("canViewFullDetails", false))
                .andExpect(result -> {
                    var model = result.getModelAndView().getModel();
                    assertThat(model.get("item")).isInstanceOf(PublicItemView.class);
                    PublicItemView publicView = (PublicItemView) model.get("item");
                    assertThat(publicView.getTitle()).isEqualTo("Lost Item - Electronics & Gadgets");
                    assertThat(publicView.getLocation()).isEqualTo("Academic & Lab Area");
                    assertThat(publicView.getSafeSummary()).contains("Academic & Lab Area");

                    @SuppressWarnings("unchecked")
                    List<?> histories = (List<?>) model.get("histories");
                    @SuppressWarnings("unchecked")
                    List<?> matches = (List<?>) model.get("matches");
                    assertThat(histories).isEmpty();
                    assertThat(matches).isEmpty();

                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Lost Item - Electronics &amp; Gadgets");
                    assertThat(html).contains("Academic &amp; Lab Area");
                    assertThat(html).doesNotContain("Wireless Headphones");
                    assertThat(html).doesNotContain("Engineering Auditorium");
                    assertThat(html).doesNotContain("Row G");
                    assertThat(html).doesNotContain("Seat 14");
                    assertThat(html).doesNotContain("Rohan Lost");
                    assertThat(html).doesNotContain("rohan.detail@college.edu");
                    assertThat(html).doesNotContain("9000011111");
                    assertThat(html).doesNotContain("SECRET_DETAIL_DESC_12");
                    assertThat(html).doesNotContain("SECRET_MARK_34");
                    assertThat(html).doesNotContain("SECRET_SPOT_56");
                    assertThat(html).doesNotContain("SECRET_REMARK_78");
                    assertThat(html).doesNotContain("Auditorium Security Desk #3");
                    assertThat(html).doesNotContain("Explainable Possible-Match Suggestions");
                    assertThat(html).doesNotContain("Correlation Rationale");
                    assertThat(html).doesNotContain("Ticket #" + savedCandidate.getId());
                    assertThat(html).doesNotContain("Chain-of-Custody Audit Timeline");
                });

        // Also check FOUND item custody location is masked from non-owner student detail view
        mockMvc.perform(get("/items/{id}", savedCandidate.getId()).with(user(browserDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("Auditorium Security Desk #3");
                    assertThat(html).doesNotContain("Desk Staff Finder");
                    assertThat(html).doesNotContain("Found custody intake");
                });
    }

    @Test
    @DisplayName("CF-SEC-01 & CF-SEC-06 (Regression #4, #5, #6): Student sees own permitted full title/location/details, non-owner sees generalized view only, and admin retains full visibility")
    void studentOwnDetailsPermittedOtherStudentPrivateBlockedAdminRetainsFullVisibility() throws Exception {
        User studentA = ensureUser("Alice Student", "alice.p0@college.edu", "P0-A", Role.STUDENT);
        User studentB = ensureUser("Bob Student", "bob.p0@college.edu", "P0-B", Role.STUDENT);
        CustomUserDetails detailsA = new CustomUserDetails(studentA);

        Item itemA = new Item(
                "Alice Blue Graph Calculator",
                ItemCategory.ELECTRONICS,
                "Alice private note ALICE_SECRET_DESC",
                "Science Building Room 302",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                studentA.getFullName(),
                LocalDateTime.now().minusHours(2)
        );
        itemA.setReporter(studentA);
        itemA.setReporterEmail(studentA.getEmail());
        itemA.setReporterPhone("9888877777");
        itemA.setBrand("Texas Instruments");
        itemA.setDistinguishingFeatures("ALICE_STICKER_MARK");
        itemA.setSpecificLocationDetails("Room 302 Desk 5");
        Item savedA = itemService.reportItem(itemA, "Alice initial remark", studentA.getFullName());

        Item itemB = new Item(
                "Bob Leather Wallet 9777766666",
                ItemCategory.BAGS_WALLETS,
                "Bob private cash note BOB_SECRET_DESC",
                "Student Union Food Court Counter 4",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                studentB.getFullName(),
                LocalDateTime.now().minusHours(1)
        );
        itemB.setReporter(studentB);
        itemB.setReporterEmail(studentB.getEmail());
        itemB.setReporterPhone("9777766666");
        itemB.setDistinguishingFeatures("BOB_MONOGRAM_MARK");
        itemB.setSpecificLocationDetails("Food Court Table 11");
        Item savedB = itemService.reportItem(itemB, "Bob private remark", studentB.getFullName());

        // Regression #4: Student A sees own permitted full title, exact location, and private details on GET /items/{id}
        mockMvc.perform(get("/items/{id}", savedA.getId()).with(user(detailsA)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", true))
                .andExpect(model().attribute("canViewFullDetails", true))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Alice Blue Graph Calculator");
                    assertThat(html).contains("Science Building Room 302");
                    assertThat(html).contains("ALICE_SECRET_DESC");
                    assertThat(html).contains("ALICE_STICKER_MARK");
                    assertThat(html).contains("Room 302 Desk 5");
                    assertThat(html).contains("alice.p0@college.edu");
                    assertThat(html).contains("9888877777");
                    assertThat(html).contains("Report registered as Reported Lost");
                    assertThat(html).doesNotContain("Alice initial remark");
                });

        // Regression #5: Student A cannot see Student B's raw title, exact location, or private info on detail or catalog
        mockMvc.perform(get("/items/{id}", savedB.getId()).with(user(detailsA)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", false))
                .andExpect(model().attribute("canViewFullDetails", false))
                .andExpect(result -> {
                    assertThat(result.getModelAndView().getModel().get("item")).isInstanceOf(PublicItemView.class);
                    PublicItemView publicB = (PublicItemView) result.getModelAndView().getModel().get("item");
                    assertThat(publicB.getTitle()).isEqualTo("Lost Item - Bags & Wallets");
                    assertThat(publicB.getLocation()).isEqualTo("Cafeteria & Student Union");

                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Lost Item - Bags &amp; Wallets");
                    assertThat(html).contains("Cafeteria &amp; Student Union");
                    assertThat(html).doesNotContain("Bob Leather Wallet");
                    assertThat(html).doesNotContain("Student Union Food Court Counter 4");
                    assertThat(html).doesNotContain("Counter 4");
                    assertThat(html).doesNotContain("Bob Student");
                    assertThat(html).doesNotContain("bob.p0@college.edu");
                    assertThat(html).doesNotContain("9777766666");
                    assertThat(html).doesNotContain("BOB_SECRET_DESC");
                    assertThat(html).doesNotContain("BOB_MONOGRAM_MARK");
                    assertThat(html).doesNotContain("Food Court Table 11");
                    assertThat(html).doesNotContain("Bob private remark");
                });

        mockMvc.perform(get("/items").with(user(detailsA)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Alice Blue Graph Calculator");
                    assertThat(html).contains("ALICE_SECRET_DESC");
                    assertThat(html).doesNotContain("Bob Leather Wallet");
                    assertThat(html).doesNotContain("Counter 4");
                    assertThat(html).doesNotContain("9777766666");
                    assertThat(html).doesNotContain("BOB_SECRET_DESC");
                    assertThat(html).doesNotContain("Food Court Table 11");
                });

        // Regression #6: Admin retains full administrative visibility (full raw title, exact location, and private details)
        mockMvc.perform(get("/items/{id}", savedB.getId()).with(user("admin@campusfind.edu").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canViewFullDetails", true))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Bob Leather Wallet 9777766666");
                    assertThat(html).contains("Student Union Food Court Counter 4");
                    assertThat(html).contains("Bob Student");
                    assertThat(html).contains("bob.p0@college.edu");
                    assertThat(html).contains("9777766666");
                    assertThat(html).contains("BOB_SECRET_DESC");
                    assertThat(html).contains("BOB_MONOGRAM_MARK");
                    assertThat(html).contains("Food Court Table 11");
                    assertThat(html).contains("Bob private remark");
                });
    }

    @Test
    @DisplayName("CF-SEC-02 (Regression #7, #8, #9): Newly registered user cannot claim unlinked legacy item while linked owner retains full report & self-recovery flow")
    void newlyRegisteredUserCannotClaimLegacyItemWhileLinkedOwnerRetainsOwnershipAndSelfRecovery() throws Exception {
        // Pre-existing legacy unlinked item in database (reporter == null)
        Item legacyItem = new Item(
                "Legacy Unlinked Kindle Paperwhite",
                ItemCategory.ELECTRONICS,
                "Legacy private serial #LEGACY_9900",
                "Hostel Block C",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Legacy Reporter",
                LocalDateTime.now().minusDays(2)
        );
        legacyItem.setReporter(null);
        legacyItem.setReporterEmail("legacy.claim.test@college.edu");
        legacyItem.setDistinguishingFeatures("Orange silicone corner bumper");
        Item savedLegacy = itemService.reportItem(legacyItem, "Legacy intake note");

        // Regression #7: New unverified student registers with matching email
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("fullName", "New Claimant")
                        .param("email", "legacy.claim.test@college.edu")
                        .param("studentId", "NEW2026")
                        .param("password", "Strong@1234")
                        .param("confirmPassword", "Strong@1234"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered=true"));

        User newlyRegistered = userRepository.findByEmailIgnoreCase("legacy.claim.test@college.edu").orElseThrow();
        CustomUserDetails newlyRegisteredDetails = new CustomUserDetails(newlyRegistered);

        // Existing legacy DB record must remain unlinked and unaltered
        assertThat(itemService.getItemById(savedLegacy.getId()).getReporter()).isNull();

        // Newly registered user sees no ownership on dashboard, detail page, or self-recover
        mockMvc.perform(get("/dashboard").with(user(newlyRegisteredDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var myItems = (List<Item>) result.getModelAndView().getModel().get("myItems");
                    assertThat(myItems).isEmpty();
                });

        mockMvc.perform(get("/items/{id}", savedLegacy.getId()).with(user(newlyRegisteredDetails)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", false))
                .andExpect(model().attribute("canViewFullDetails", false))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("LEGACY_9900");
                    assertThat(html).doesNotContain("Orange silicone corner bumper");
                    assertThat(html).doesNotContain("I Found My Item");
                });

        mockMvc.perform(post("/items/{id}/self-recover", savedLegacy.getId())
                        .with(user(newlyRegisteredDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage",
                        "Access denied: You are only permitted to resolve your own lost item reports."));
        assertThat(itemService.getItemById(savedLegacy.getId()).getStatus()).isEqualTo(ItemStatus.REPORTED_LOST);

        // Admin retains access to review legacy unlinked record
        mockMvc.perform(get("/items/{id}", savedLegacy.getId()).with(user("admin@campusfind.edu").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Legacy Unlinked Record");
                    assertThat(html).contains("legacy.claim.test@college.edu");
                    assertThat(html).contains("LEGACY_9900");
                });

        // Regression #8 & #9: Legitimate linked owner can create a new report, retain ownership, and self-recover it
        mockMvc.perform(post("/items/report/lost")
                        .with(user(newlyRegisteredDetails))
                        .with(csrf())
                        .param("title", "Legitimate Owner Headphones")
                        .param("category", "ELECTRONICS")
                        .param("description", "Noise cancelling headphones owned by registered student")
                        .param("location", "Main Library")
                        .param("dateEvent", LocalDateTime.now().minusMinutes(30).toString().substring(0, 16))
                        .param("initialRemarks", "Self submitted via portal"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        Item ownedReport = itemRepository.findOwnedItemsOrderByCreatedAtDesc(newlyRegistered.getId()).stream()
                .filter(i -> "Legitimate Owner Headphones".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();
        assertThat(ownedReport.getReporter()).isNotNull();
        assertThat(ownedReport.getReporter().getId()).isEqualTo(newlyRegistered.getId());

        mockMvc.perform(get("/items/{id}", ownedReport.getId()).with(user(newlyRegisteredDetails)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("isOwner", true))
                .andExpect(model().attribute("canViewFullDetails", true));

        mockMvc.perform(post("/items/{id}/self-recover", ownedReport.getId())
                        .with(user(newlyRegisteredDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(itemService.getItemById(ownedReport.getId()).getStatus()).isEqualTo(ItemStatus.RETURNED);
    }

    @Test
    @DisplayName("P0 Photo Auth: Enforces owner/admin-only direct photo access across anonymous, non-owner, owner, admin, legacy unlinked, and missing-photo requests")
    void directItemPhotoAuthorizationPolicyEnforced() throws Exception {
        byte[] pngBytes = validTestPngBytes();
        MockMultipartFile ownerPhoto = new MockMultipartFile("photo", "owner-card.png", "image/png", pngBytes);

        User ownerUser = ensureUser("Photo Owner", "photo.owner@college.edu", "PH-OWN-1", Role.STUDENT);
        User otherStudent = ensureUser("Other Student", "photo.other@college.edu", "PH-OTH-2", Role.STUDENT);
        User legacyMatchingEmailUser = ensureUser("Legacy Photo Claimant", "legacy.photo@college.edu", "PH-LEG-3", Role.STUDENT);
        User adminUser = ensureUser("Photo Admin", "photo.admin@campusfind.edu", "PH-ADM-4", Role.ADMIN);

        CustomUserDetails ownerDetails = new CustomUserDetails(ownerUser);
        CustomUserDetails otherDetails = new CustomUserDetails(otherStudent);
        CustomUserDetails legacyClaimantDetails = new CustomUserDetails(legacyMatchingEmailUser);
        CustomUserDetails adminDetails = new CustomUserDetails(adminUser);

        // Create linked item with photo as ownerUser
        mockMvc.perform(multipart("/items/report/lost")
                        .file(ownerPhoto)
                        .with(user(ownerDetails))
                        .with(csrf())
                        .param("title", "Owner Protected Photo Item")
                        .param("category", "IDENTITY_CARDS")
                        .param("description", "Student card with attached photo")
                        .param("location", "Main Library")
                        .param("dateEvent", LocalDateTime.now().minusMinutes(15).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection());

        Item ownerItem = itemRepository.findOwnedItemsOrderByCreatedAtDesc(ownerUser.getId()).stream()
                .filter(i -> "Owner Protected Photo Item".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();
        assertThat(ownerItem.getImagePath()).isNotBlank();

        // Create legacy unlinked item reusing stored image file (reporter == null, email matches legacyMatchingEmailUser)
        Item legacyItemWithPhoto = new Item(
                "Legacy Unlinked Photo Item",
                ItemCategory.ELECTRONICS,
                "Legacy item with photo",
                "Cafeteria",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Legacy Uploader",
                LocalDateTime.now().minusDays(1)
        );
        legacyItemWithPhoto.setReporter(null);
        legacyItemWithPhoto.setReporterEmail("legacy.photo@college.edu");
        legacyItemWithPhoto.setImagePath(ownerItem.getImagePath());
        Item savedLegacyPhotoItem = itemService.reportItem(legacyItemWithPhoto, "Legacy report with photo");

        // Create linked item with NO photo attached
        Item ownerNoPhotoItem = new Item(
                "Owner Item Without Photo",
                ItemCategory.KEYS,
                "Silver keys without photo",
                "Hostel Area",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                ownerUser.getFullName(),
                LocalDateTime.now().minusHours(1)
        );
        ownerNoPhotoItem.setReporter(ownerUser);
        ownerNoPhotoItem.setReporterEmail(ownerUser.getEmail());
        Item savedOwnerNoPhoto = itemService.reportItem(ownerNoPhotoItem, "No photo report", ownerUser.getFullName());

        // 1. Anonymous visitor is redirected to /login by Spring Security before reaching getItemPhoto()
        mockMvc.perform(get("/items/{id}/photo", ownerItem.getId()).with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        // 2. Non-owner student cannot retrieve another student's item photo (non-disclosing 404)
        mockMvc.perform(get("/items/{id}/photo", ownerItem.getId())
                        .with(user(otherDetails))
                        .param("reporterEmail", ownerUser.getEmail()))
                .andExpect(status().isNotFound());

        // 3. Linked owner retrieves their own photo with security headers and no-store cache control
        mockMvc.perform(get("/items/{id}/photo", ownerItem.getId()).with(user(ownerDetails)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(result -> {
                    String cacheControl = result.getResponse().getHeader("Cache-Control");
                    assertThat(cacheControl).contains("no-store");
                    byte[] responseBytes = result.getResponse().getContentAsByteArray();
                    var decoded = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(responseBytes));
                    assertThat(decoded).isNotNull();
                    assertThat(decoded.getWidth()).isEqualTo(12);
                    assertThat(decoded.getHeight()).isEqualTo(12);
                });

        // 4. Admin can retrieve any student or legacy item photo with no-store cache control
        mockMvc.perform(get("/items/{id}/photo", ownerItem.getId()).with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(result -> assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store"));

        mockMvc.perform(get("/items/{id}/photo", savedLegacyPhotoItem.getId()).with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(result -> assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store"));

        // 5. Legacy unlinked item with matching email cannot be retrieved by matching student (404)
        mockMvc.perform(get("/items/{id}/photo", savedLegacyPhotoItem.getId())
                        .with(user(legacyClaimantDetails))
                        .param("reporterEmail", "legacy.photo@college.edu"))
                .andExpect(status().isNotFound());

        // 6. Item with no photo returns 404 even for verified owner and admin
        mockMvc.perform(get("/items/{id}/photo", savedOwnerNoPhoto.getId()).with(user(ownerDetails)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/items/{id}/photo", savedOwnerNoPhoto.getId()).with(user(adminDetails)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("P0 History Privacy: Owner sees status transitions and safe actor without admin remarks or proof details; admin sees full audit remarks")
    void ownerHistoryHidesAdminRemarksAndProofDetailsWhileRetainingAdminVisibility() throws Exception {
        User owner = ensureUser("Priya Owner", "priya.history@college.edu", "HIS-1", Role.STUDENT);
        User unrelatedStudent = ensureUser("Unrelated Student", "unrelated.history@college.edu", "HIS-2", Role.STUDENT);
        User admin = ensureUser("Admin Officer", "admin.history@campusfind.edu", "HIS-ADM", Role.ADMIN);
        CustomUserDetails ownerDetails = new CustomUserDetails(owner);
        CustomUserDetails unrelatedDetails = new CustomUserDetails(unrelatedStudent);
        CustomUserDetails adminDetails = new CustomUserDetails(admin);

        Item lostItem = new Item(
                "Owner Verified Laptop",
                ItemCategory.ELECTRONICS,
                "Laptop description",
                "Main Library",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                owner.getFullName(),
                LocalDateTime.of(2026, 11, 10, 10, 15)
        );
        lostItem.setReporter(owner);
        lostItem.setReporterEmail(owner.getEmail());
        Item saved = itemService.reportItem(lostItem, "Owner submission remark SECRET_OWNER_NOTE", owner.getFullName());

        itemService.updateItemStatus(
                saved.getId(),
                ItemStatus.POTENTIALLY_FOUND,
                "Matched by staff member",
                "Officer Raman"
        );
        itemService.updateItemStatus(
                saved.getId(),
                ItemStatus.VERIFYING_OWNERSHIP,
                "[Proof Verified: Student ID + Screen Passcode] Matched private unlock code 4499",
                "admin.reviewer@campusfind.edu"
        );

        // Linked owner self-recovers the item
        mockMvc.perform(post("/items/{id}/self-recover", saved.getId())
                        .with(user(ownerDetails))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        // Owner sees status transitions, timestamps, and ONLY generic labels (Student Owner / Campus Admin),
        // NOT staff personal names, email actors, admin remarks, or proof details
        mockMvc.perform(get("/items/{id}", saved.getId()).with(user(ownerDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    List<?> histories = (List<?>) result.getModelAndView().getModel().get("histories");
                    assertThat(histories).hasSize(4);
                    assertThat(histories).allMatch(h -> h instanceof OwnerHistoryView);
                    @SuppressWarnings("unchecked")
                    List<OwnerHistoryView> ownerHistories = (List<OwnerHistoryView>) histories;
                    assertThat(ownerHistories).extracting(OwnerHistoryView::getActorLabel)
                            .containsExactly("Student Owner", "Campus Admin", "Campus Admin", "Campus Admin");

                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("Chain-of-Custody Audit Timeline");
                    assertThat(html).contains("Verifying Ownership");
                    assertThat(html).contains("Campus Admin");
                    assertThat(html).contains("Student Owner");
                    assertThat(html).contains("Status updated from Potentially Found to Verifying Ownership");
                    assertThat(html).doesNotContain("Officer Raman");
                    assertThat(html).doesNotContain("admin.reviewer@campusfind.edu");
                    assertThat(html).doesNotContain("Proof Verified");
                    assertThat(html).doesNotContain("Screen Passcode");
                    assertThat(html).doesNotContain("Matched private unlock code 4499");
                    assertThat(html).doesNotContain("Matched by staff member");
                    assertThat(html).doesNotContain("SECRET_OWNER_NOTE");
                });

        // Admin still sees full stored ItemHistory including original actors, remarks & proof notes
        mockMvc.perform(get("/items/{id}", saved.getId()).with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    List<?> histories = (List<?>) result.getModelAndView().getModel().get("histories");
                    assertThat(histories).hasSize(4);
                    assertThat(histories).allMatch(h -> h instanceof ItemHistory);

                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("[Proof Verified: Student ID + Screen Passcode] Matched private unlock code 4499");
                    assertThat(html).contains("Matched by staff member");
                    assertThat(html).contains("SECRET_OWNER_NOTE");
                    assertThat(html).contains("Officer Raman");
                    assertThat(html).contains("admin.reviewer@campusfind.edu");
                });

        // Anonymous visitor is redirected to /login; unrelated student sees no history
        mockMvc.perform(get("/items/{id}", saved.getId()).with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        mockMvc.perform(get("/items/{id}", saved.getId()).with(user(unrelatedDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    List<?> histories = (List<?>) result.getModelAndView().getModel().get("histories");
                    assertThat(histories).isEmpty();
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("Chain-of-Custody Audit Timeline");
                    assertThat(html).doesNotContain("Matched private unlock code 4499");
                    assertThat(html).doesNotContain("Officer Raman");
                });

        // Underlying database remarks remain completely untouched
        List<ItemHistory> dbHistories = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(saved.getId());
        assertThat(dbHistories).extracting(ItemHistory::getRemarks).contains(
                "Self-recovered by student owner.",
                "[Proof Verified: Student ID + Screen Passcode] Matched private unlock code 4499",
                "Matched by staff member",
                "Owner submission remark SECRET_OWNER_NOTE"
        );

        // Verify OwnerHistoryView resolves actor strictly from changedBy without inspecting remarks
        ItemHistory trimmedOwnerActor = new ItemHistory(saved, ItemStatus.REPORTED_LOST, ItemStatus.RETURNED, "Any note", "  student owner  ");
        ItemHistory remarksOnlySelfRecover = new ItemHistory(saved, ItemStatus.REPORTED_LOST, ItemStatus.RETURNED, "Self-recovered by student owner.", "Officer Raman");
        ItemHistory nullActorSelfRecover = new ItemHistory(saved, ItemStatus.REPORTED_LOST, ItemStatus.RETURNED, "Self-recovered by student owner.", null);
        ItemHistory blankActor = new ItemHistory();
        blankActor.setChangedBy("   ");
        blankActor.setRemarks("Self-recovered");

        assertThat(OwnerHistoryView.from(trimmedOwnerActor).getActorLabel()).isEqualTo("Student Owner");
        assertThat(OwnerHistoryView.from(remarksOnlySelfRecover).getActorLabel()).isEqualTo("Campus Admin");
        assertThat(OwnerHistoryView.from(nullActorSelfRecover).getActorLabel()).isEqualTo("Campus Admin");
        assertThat(OwnerHistoryView.from(blankActor).getActorLabel()).isEqualTo("Campus Admin");
    }

    @Test
    @DisplayName("P0 Timestamp Privacy: Public catalog and detail show incident date only without time while owner and admin retain exact timestamp")
    void publicViewsExposeIncidentDateOnlyWhileOwnerAndAdminRetainExactTimestamp() throws Exception {
        User owner = ensureUser("Time Owner", "time.owner@college.edu", "TM-1", Role.STUDENT);
        User otherStudent = ensureUser("Time Other", "time.other@college.edu", "TM-2", Role.STUDENT);
        User admin = ensureUser("Time Admin", "time.admin@campusfind.edu", "TM-ADM", Role.ADMIN);
        CustomUserDetails ownerDetails = new CustomUserDetails(owner);
        CustomUserDetails otherDetails = new CustomUserDetails(otherStudent);
        CustomUserDetails adminDetails = new CustomUserDetails(admin);

        LocalDateTime exactTime = LocalDateTime.of(2026, 11, 15, 14, 37);
        Item timedItem = new Item(
                "Precision Watch",
                ItemCategory.CLOTHING_ACCESSORIES,
                "Wristwatch description",
                "Main Library",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                owner.getFullName(),
                exactTime
        );
        timedItem.setReporter(owner);
        timedItem.setReporterEmail(owner.getEmail());
        Item saved = itemService.reportItem(timedItem, "Reported watch", owner.getFullName());

        // Anonymous requests redirect to /login
        mockMvc.perform(get("/items/{id}", saved.getId()).with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
        mockMvc.perform(get("/items").with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        // Non-owner student detail and catalog expose date ONLY ("15 Nov 2026"), not "14:37"
        mockMvc.perform(get("/items/{id}", saved.getId()).with(user(otherDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    PublicItemView view = (PublicItemView) result.getModelAndView().getModel().get("item");
                    assertThat(view.getEventDate()).isEqualTo(exactTime.toLocalDate());
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("15 Nov 2026");
                    assertThat(html).doesNotContain("14:37");
                });

        mockMvc.perform(get("/items").with(user(otherDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var page = (org.springframework.data.domain.Page<CatalogItemView>) result.getModelAndView().getModel().get("itemsPage");
                    CatalogItemView row = page.getContent().stream()
                            .filter(r -> r.getId().equals(saved.getId()))
                            .findFirst()
                            .orElseThrow();
                    assertThat(row.getEventDate()).isEqualTo(exactTime.toLocalDate());
                    assertThat(row.getExactDateEvent()).isNull();
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).contains("15 Nov 2026");
                    assertThat(html).doesNotContain("14:37");
                });

        // Linked owner and admin retain exact timestamp ("15 Nov 2026, 14:37") on detail and catalog
        for (var authProc : List.of(user(ownerDetails), user(adminDetails))) {
            mockMvc.perform(get("/items/{id}", saved.getId()).with(authProc))
                    .andExpect(status().isOk())
                    .andExpect(result -> {
                        String html = result.getResponse().getContentAsString();
                        assertThat(html).contains("15 Nov 2026, 14:37");
                    });

            mockMvc.perform(get("/items").with(authProc))
                    .andExpect(status().isOk())
                    .andExpect(result -> {
                        @SuppressWarnings("unchecked")
                        var page = (org.springframework.data.domain.Page<CatalogItemView>) result.getModelAndView().getModel().get("itemsPage");
                        CatalogItemView row = page.getContent().stream()
                                .filter(r -> r.getId().equals(saved.getId()))
                                .findFirst()
                                .orElseThrow();
                        assertThat(row.getExactDateEvent()).isEqualTo(exactTime);
                        String html = result.getResponse().getContentAsString();
                        assertThat(html).contains("15 Nov 2026, 14:37");
                    });
        }

        // Underlying database timestamp remains untouched
        assertThat(itemService.getItemById(saved.getId()).getDateEvent()).isEqualTo(exactTime);
    }

    @Test
    @DisplayName("P0 Campus Zones: Boundary-based zone generalization prevents false matches and agrees with public keyword search")
    void campusZoneBoundaryMatchingAndSearchAgreementEnforced() throws Exception {
        Item groundFloorItem = itemService.reportItem(new Item(
                "Unsafe Ground Floor Title",
                ItemCategory.OTHERS,
                "Desc 1",
                "ground floor, room 204",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Student 1",
                LocalDateTime.of(2026, 11, 16, 9, 0)
        ), "Note 1");

        Item labelCounterItem = itemService.reportItem(new Item(
                "Unsafe Label Counter Title",
                ItemCategory.OTHERS,
                "Desc 2",
                "label counter",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Student 2",
                LocalDateTime.of(2026, 11, 16, 10, 0)
        ), "Note 2");

        Item sportsGroundItem = itemService.reportItem(new Item(
                "Unsafe Sports Ground Title",
                ItemCategory.CLOTHING_ACCESSORIES,
                "Desc 3",
                "sports ground",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Student 3",
                LocalDateTime.of(2026, 11, 16, 11, 0)
        ), "Note 3");

        Item scienceLabItem = itemService.reportItem(new Item(
                "Unsafe Science Lab Title",
                ItemCategory.ELECTRONICS,
                "Desc 4",
                "science lab",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Student 4",
                LocalDateTime.of(2026, 11, 16, 12, 0)
        ), "Note 4");

        Item readingHallItem = itemService.reportItem(new Item(
                "Unsafe Reading Hall Title",
                ItemCategory.BOOKS_STATIONERY,
                "Desc 5",
                "reading hall",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Student 5",
                LocalDateTime.of(2026, 11, 16, 13, 0)
        ), "Note 5");

        // Direct unit check on PublicItemView generalization
        assertThat(PublicItemView.generalizeLocation("ground floor, room 204")).isEqualTo("Campus Grounds");
        assertThat(PublicItemView.generalizeLocation("label counter")).isEqualTo("Campus Grounds");
        assertThat(PublicItemView.generalizeLocation("sports ground")).isEqualTo("Sports & Recreation Area");
        assertThat(PublicItemView.generalizeLocation("science lab")).isEqualTo("Academic & Lab Area");
        assertThat(PublicItemView.generalizeLocation("reading hall")).isEqualTo("Library Area");

        // Verify anonymous GET /items/{id} and GET /items redirect to /login
        mockMvc.perform(get("/items/{id}", groundFloorItem.getId()).with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
        mockMvc.perform(get("/items").param("keyword", "Sports").with(anonymous()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        User zoneViewer = ensureUser("Zone Viewer", "zone.viewer@college.edu", "ZV-1", Role.STUDENT);
        CustomUserDetails zoneViewerDetails = new CustomUserDetails(zoneViewer);

        // Verify non-owner student GET /items/{id} never leaks raw location and renders generalized zone
        mockMvc.perform(get("/items/{id}", groundFloorItem.getId()).with(user(zoneViewerDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    PublicItemView view = (PublicItemView) result.getModelAndView().getModel().get("item");
                    assertThat(view.getLocation()).isEqualTo("Campus Grounds");
                    assertThat(view.getTitle()).isEqualTo("Lost Item - Other Miscellaneous");
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("ground floor, room 204");
                    assertThat(html).doesNotContain("Sports &amp; Recreation Area");
                });

        mockMvc.perform(get("/items/{id}", labelCounterItem.getId()).with(user(zoneViewerDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    PublicItemView view = (PublicItemView) result.getModelAndView().getModel().get("item");
                    assertThat(view.getLocation()).isEqualTo("Campus Grounds");
                    String html = result.getResponse().getContentAsString();
                    assertThat(html).doesNotContain("label counter");
                    assertThat(html).doesNotContain("Academic &amp; Lab Area");
                });

        // Verify ItemSpecification.filterPublic / GET /items search agrees with generalized location mapping:
        // "Sports" finds sportsGroundItem ONLY (never groundFloorItem)
        mockMvc.perform(get("/items").param("keyword", "Sports").with(user(zoneViewerDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var page = (org.springframework.data.domain.Page<CatalogItemView>) result.getModelAndView().getModel().get("itemsPage");
                    assertThat(page.getContent()).extracting(CatalogItemView::getId)
                            .contains(sportsGroundItem.getId())
                            .doesNotContain(groundFloorItem.getId());
                });

        // "Academic" finds scienceLabItem ONLY (never labelCounterItem)
        mockMvc.perform(get("/items").param("keyword", "Academic").with(user(zoneViewerDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var page = (org.springframework.data.domain.Page<CatalogItemView>) result.getModelAndView().getModel().get("itemsPage");
                    assertThat(page.getContent()).extracting(CatalogItemView::getId)
                            .contains(scienceLabItem.getId())
                            .doesNotContain(labelCounterItem.getId());
                });

        // "reading hall" and "Library" find readingHallItem and return generalized "Library Area" (never raw location)
        mockMvc.perform(get("/items").param("keyword", "reading hall").with(user(zoneViewerDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var page = (org.springframework.data.domain.Page<CatalogItemView>) result.getModelAndView().getModel().get("itemsPage");
                    assertThat(page.getContent()).extracting(CatalogItemView::getId).contains(readingHallItem.getId());
                    assertThat(page.getContent()).extracting(CatalogItemView::getLocation).containsOnly("Library Area");
                });

        mockMvc.perform(get("/items").param("keyword", "Library").with(user(zoneViewerDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var page = (org.springframework.data.domain.Page<CatalogItemView>) result.getModelAndView().getModel().get("itemsPage");
                    assertThat(page.getContent()).extracting(CatalogItemView::getId).contains(readingHallItem.getId());
                    assertThat(result.getResponse().getContentAsString()).doesNotContain("reading hall");
                });

        // "Campus Grounds" finds groundFloorItem and labelCounterItem (both generalized to Campus Grounds)
        mockMvc.perform(get("/items").param("keyword", "Campus Grounds").with(user(zoneViewerDetails)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    var page = (org.springframework.data.domain.Page<CatalogItemView>) result.getModelAndView().getModel().get("itemsPage");
                    assertThat(page.getContent()).extracting(CatalogItemView::getId)
                            .contains(groundFloorItem.getId(), labelCounterItem.getId())
                            .doesNotContain(sportsGroundItem.getId(), scienceLabItem.getId(), readingHallItem.getId());
                });
    }

    @Test
    @DisplayName("Orphaned photo guard: form validation errors do not store uploaded photo on disk")
    void submitReportWithValidationErrorsDoesNotStorePhoto() throws Exception {
        User student = ensureUser("Upload Guard Student", "upload.guard@college.edu", "UG-1", Role.STUDENT);
        CustomUserDetails studentDetails = new CustomUserDetails(student);

        byte[] pngBytes = validTestPngBytes();
        MockMultipartFile validPhoto = new MockMultipartFile("photo", "orphan-candidate.png", "image/png", pngBytes);

        java.nio.file.Path dir = java.nio.file.Paths.get(uploadDir);
        java.util.Set<String> filesBefore;
        try (var stream = java.nio.file.Files.list(dir)) {
            filesBefore = stream.map(p -> p.getFileName().toString()).collect(java.util.stream.Collectors.toSet());
        }

        // Submit form with blank title (ordinary validation error) alongside a valid PNG upload
        mockMvc.perform(multipart("/items/report/lost")
                        .file(validPhoto)
                        .with(user(studentDetails))
                        .with(csrf())
                        .param("title", "   ")
                        .param("category", "ELECTRONICS")
                        .param("description", "Valid description for item")
                        .param("location", "Main Library")
                        .param("dateEvent", LocalDateTime.now().minusMinutes(10).toString().substring(0, 16)))
                .andExpect(status().isOk())
                .andExpect(view().name("items/report-lost"))
                .andExpect(model().hasErrors());

        java.util.Set<String> filesAfter;
        try (var stream = java.nio.file.Files.list(dir)) {
            filesAfter = stream.map(p -> p.getFileName().toString()).collect(java.util.stream.Collectors.toSet());
        }
        assertThat(filesAfter).isEqualTo(filesBefore);
    }

    @Test
    @DisplayName("Orphaned photo guard: invalid photo is rejected with field error and no file retained on disk")
    void submitReportWithInvalidPhotoIsRejectedAndNoFileRetained() throws Exception {
        User student = ensureUser("Invalid Photo Student", "invalid.photo@college.edu", "IP-1", Role.STUDENT);
        CustomUserDetails studentDetails = new CustomUserDetails(student);

        MockMultipartFile spoofedPng = new MockMultipartFile(
                "photo", "spoofed.png", "image/png", "not-a-real-png-binary".getBytes()
        );

        java.nio.file.Path dir = java.nio.file.Paths.get(uploadDir);
        java.util.Set<String> filesBefore;
        try (var stream = java.nio.file.Files.list(dir)) {
            filesBefore = stream.map(p -> p.getFileName().toString()).collect(java.util.stream.Collectors.toSet());
        }

        mockMvc.perform(multipart("/items/report/found")
                        .file(spoofedPng)
                        .with(user(studentDetails))
                        .with(csrf())
                        .param("title", "Found Umbrella")
                        .param("category", "CLOTHING_ACCESSORIES")
                        .param("description", "Black umbrella left near hall")
                        .param("location", "Main Library")
                        .param("custodyLocation", "Main Security Gate 1 Booth")
                        .param("dateEvent", LocalDateTime.now().minusMinutes(10).toString().substring(0, 16)))
                .andExpect(status().isOk())
                .andExpect(view().name("items/report-found"))
                .andExpect(model().attributeHasFieldErrors("itemForm", "photo"));

        java.util.Set<String> filesAfter;
        try (var stream = java.nio.file.Files.list(dir)) {
            filesAfter = stream.map(p -> p.getFileName().toString()).collect(java.util.stream.Collectors.toSet());
        }
        assertThat(filesAfter).isEqualTo(filesBefore);
    }

    @Test
    @DisplayName("Orphaned photo guard: valid photo submission persists file on disk and associates imagePath with created report")
    void submitReportWithValidPhotoStoresAndAssociatesFile() throws Exception {
        User student = ensureUser("Valid Photo Student", "valid.photo@college.edu", "VP-1", Role.STUDENT);
        CustomUserDetails studentDetails = new CustomUserDetails(student);

        byte[] pngBytes = validTestPngBytes();
        MockMultipartFile validPhoto = new MockMultipartFile("photo", "valid-report.png", "image/png", pngBytes);

        mockMvc.perform(multipart("/items/report/lost")
                        .file(validPhoto)
                        .with(user(studentDetails))
                        .with(csrf())
                        .param("title", "Student Backpack With Photo")
                        .param("category", "BAGS_WALLETS")
                        .param("description", "Blue canvas backpack")
                        .param("location", "Main Library")
                        .param("dateEvent", LocalDateTime.now().minusMinutes(10).toString().substring(0, 16)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        Item created = itemRepository.findOwnedItemsOrderByCreatedAtDesc(student.getId()).stream()
                .filter(i -> "Student Backpack With Photo".equals(i.getTitle()))
                .findFirst()
                .orElseThrow();
        assertThat(created.getImagePath()).isNotBlank().endsWith(".png");
        assertThat(java.nio.file.Files.exists(java.nio.file.Paths.get(uploadDir).resolve(created.getImagePath()))).isTrue();
    }

    private byte[] validTestPngBytes() throws java.io.IOException {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(12, 12, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
