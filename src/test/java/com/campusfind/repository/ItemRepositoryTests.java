package com.campusfind.repository;

import com.campusfind.entity.Item;
import com.campusfind.entity.ItemHistory;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
class ItemRepositoryTests {

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private ItemHistoryRepository itemHistoryRepository;

    @Autowired
    private TestEntityManager entityManager;

    private Item savedLostItem;
    private Item savedFoundItem;

    @BeforeEach
    void setUpTestData() {
        itemHistoryRepository.deleteAll();
        itemRepository.deleteAll();

        Item lostItem = new Item();
        lostItem.setTitle("Scientific Calculator fx-991CW");
        lostItem.setCategory(ItemCategory.ELECTRONICS);
        lostItem.setDescription("White casing scientific calculator left on desk 4");
        lostItem.setLocation("Main Library Reading Hall");
        lostItem.setReportType(ReportType.LOST);
        lostItem.setStatus(ItemStatus.REPORTED_LOST);
        lostItem.setReporterName("A. Varma");
        lostItem.setBrand("Casio");
        lostItem.setReporterEmail("avarma@college.edu");
        lostItem.setDateEvent(LocalDateTime.now().minusDays(1));
        savedLostItem = entityManager.persistAndFlush(lostItem);

        Item foundItem = new Item();
        foundItem.setTitle("Hostel Room Key Bundle");
        foundItem.setBrand("Godrej");
        foundItem.setCategory(ItemCategory.KEYS);
        foundItem.setDescription("Two brass keys attached to a blue spiral keychain");
        foundItem.setLocation("College Cafeteria counter");
        foundItem.setCustodyLocation("Security Gate 1");
        foundItem.setReportType(ReportType.FOUND);
        foundItem.setStatus(ItemStatus.REPORTED_FOUND);
        foundItem.setReporterName("Security Officer Raman");
        foundItem.setDateEvent(LocalDateTime.now().minusHours(3));
        savedFoundItem = entityManager.persistAndFlush(foundItem);
    }

    @Test
    @DisplayName("Item is persisted with generated ID and timestamps")
    void itemPersistedWithIdAndTimestamps() {
        assertThat(savedLostItem.getId()).isNotNull();
        assertThat(savedLostItem.getCreatedAt()).isNotNull();
        assertThat(savedLostItem.getUpdatedAt()).isNotNull();
    }

    @Test
    @DisplayName("Find item by persistent ID returns correct record")
    void findByIdReturnsItem() {
        Optional<Item> result = itemRepository.findById(savedLostItem.getId());
        assertThat(result).isPresent();
        assertThat(result.get().getTitle()).isEqualTo("Scientific Calculator fx-991CW");
        assertThat(result.get().getCategory()).isEqualTo(ItemCategory.ELECTRONICS);
    }

    @Test
    @DisplayName("Search with specification filters by report type")
    void searchFiltersByReportType() {
        Specification<Item> specLost = ItemSpecification.filter(null, ReportType.LOST, null, null);
        List<Item> lostItems = itemRepository.findAll(specLost);
        assertThat(lostItems).hasSize(1);
        assertThat(lostItems.get(0).getTitle()).contains("Calculator");

        Specification<Item> specFound = ItemSpecification.filter(null, ReportType.FOUND, null, null);
        List<Item> foundItems = itemRepository.findAll(specFound);
        assertThat(foundItems).hasSize(1);
        assertThat(foundItems.get(0).getTitle()).contains("Key");
    }

    @Test
    @DisplayName("Search with specification filters by category")
    void searchFiltersByCategory() {
        Specification<Item> spec = ItemSpecification.filter(null, null, ItemCategory.KEYS, null);
        List<Item> results = itemRepository.findAll(spec);
        assertThat(results).hasSize(1);
        assertThat(results.get(0).getCategory()).isEqualTo(ItemCategory.KEYS);
    }

    @Test
    @DisplayName("Search with keyword matches title, description, or location")
    void searchByKeywordMatchesMultipleFields() {
        // Match in title
        Specification<Item> specTitle = ItemSpecification.filter("calculator", null, null, null);
        assertThat(itemRepository.findAll(specTitle)).hasSize(1);

        // Match in description
        Specification<Item> specDesc = ItemSpecification.filter("spiral", null, null, null);
        assertThat(itemRepository.findAll(specDesc)).hasSize(1);

        // Match in location
        Specification<Item> specLoc = ItemSpecification.filter("library", null, null, null);
        assertThat(itemRepository.findAll(specLoc)).hasSize(1);

        // Match in brand
        Specification<Item> specBrand = ItemSpecification.filter("godrej", null, null, null);
        assertThat(itemRepository.findAll(specBrand)).hasSize(1);

        // No match
        Specification<Item> specNone = ItemSpecification.filter("umbrella", null, null, null);
        assertThat(itemRepository.findAll(specNone)).isEmpty();
    }

    @Test
    @DisplayName("Search supports pagination and deterministic sorting")
    void searchSupportsPaginationAndSorting() {
        PageRequest pageRequest = PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "dateEvent"));
        Specification<Item> allSpec = ItemSpecification.filter(null, null, null, null);
        Page<Item> page = itemRepository.findAll(allSpec, pageRequest);

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent()).hasSize(1);
        // Most recent first: found item was 3 hours ago, lost was 1 day ago
        assertThat(page.getContent().get(0).getId()).isEqualTo(savedFoundItem.getId());
    }

    @Test
    @DisplayName("Aggregate metric queries return correct counts")
    void aggregateMetricsReturnAccurateCounts() {
        assertThat(itemRepository.countByReportType(ReportType.LOST)).isEqualTo(1);
        assertThat(itemRepository.countByReportType(ReportType.FOUND)).isEqualTo(1);

        assertThat(itemRepository.countByStatus(ItemStatus.REPORTED_LOST)).isEqualTo(1);
        assertThat(itemRepository.countByStatus(ItemStatus.CLAIMED)).isZero();

        assertThat(itemRepository.countByCategory(ItemCategory.ELECTRONICS)).isEqualTo(1);
        assertThat(itemRepository.countByCategory(ItemCategory.BOOKS_STATIONERY)).isZero();
    }

    @Test
    @DisplayName("Item history records persist and link correctly to Item")
    void itemHistoryPersistsAndQueriesCorrectly() {
        ItemHistory history1 = new ItemHistory(savedFoundItem, ItemStatus.REPORTED_FOUND, ItemStatus.REPORTED_FOUND, "Initial found report", "Admin");
        entityManager.persistAndFlush(history1);

        ItemHistory history2 = new ItemHistory(savedFoundItem, ItemStatus.REPORTED_FOUND, ItemStatus.CLAIMED, "Student ID verified", "Security Desk");
        entityManager.persistAndFlush(history2);

        List<ItemHistory> histories = itemHistoryRepository.findByItemIdOrderByChangedAtDesc(savedFoundItem.getId());
        assertThat(histories).hasSize(2);
        assertThat(histories.get(0).getNewStatus()).isEqualTo(ItemStatus.CLAIMED);

        List<ItemHistory> globalRecent = itemHistoryRepository.findTop6ByOrderByChangedAtDesc();
        assertThat(globalRecent).hasSize(2);
    }

    @Test
    @DisplayName("Verification queue queries items in verification statuses")
    void verificationQueueQueriesTargetStatuses() {
        savedLostItem.setStatus(ItemStatus.POTENTIALLY_FOUND);
        entityManager.persistAndFlush(savedLostItem);

        List<Item> queue = itemRepository.findTop5ByStatusInOrderByUpdatedAtDesc(
                List.of(ItemStatus.VERIFYING_OWNERSHIP, ItemStatus.CLAIMED, ItemStatus.POTENTIALLY_FOUND)
        );
        assertThat(queue).hasSize(1);
        assertThat(queue.get(0).getStatus()).isEqualTo(ItemStatus.POTENTIALLY_FOUND);
    }

    @Test
    @DisplayName("Database constraints reject null title")
    void databaseConstraintRejectsNullTitle() {
        Item invalidItem = new Item();
        invalidItem.setTitle(null); // Violates nullable = false
        invalidItem.setCategory(ItemCategory.BOOKS_STATIONERY);
        invalidItem.setDescription("Test");
        invalidItem.setLocation("Test");
        invalidItem.setReportType(ReportType.LOST);
        invalidItem.setStatus(ItemStatus.REPORTED_LOST);
        invalidItem.setReporterName("Test");
        invalidItem.setDateEvent(LocalDateTime.now());

        assertThatThrownBy(() -> entityManager.persistAndFlush(invalidItem))
                .isInstanceOf(Exception.class);
    }
}
