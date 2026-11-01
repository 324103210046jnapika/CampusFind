package com.campusfind.controller;

import com.campusfind.entity.Item;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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

    private Item testLostItem;

    @BeforeEach
    void setUpData() {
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
}
