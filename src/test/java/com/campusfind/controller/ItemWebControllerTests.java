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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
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
                        .param("newStatus", "CLAIMED")
                        .param("changedBy", "Admin")
                        .param("remarks", "Illegal transition"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/" + testLostItem.getId()))
                .andExpect(flash().attributeExists("errorMessage"));

        Item unchanged = itemService.getItemById(testLostItem.getId());
        assertThat(unchanged.getStatus()).isEqualTo(ItemStatus.REPORTED_LOST);
    }
}
