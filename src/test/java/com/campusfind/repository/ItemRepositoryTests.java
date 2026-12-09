package com.campusfind.repository;

import com.campusfind.dto.PublicItemView;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

        List<ItemHistory> histories = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(savedFoundItem.getId());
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

    @Test
    @DisplayName("History ordering uses descending ID tiebreaker when changedAt timestamps are identical")
    void historyOrderingBreaksTimestampTiesByDescendingId() {
        LocalDateTime identicalTimestamp = LocalDateTime.of(2026, 12, 1, 12, 0, 0);

        ItemHistory earlierRecord = new ItemHistory(
                savedLostItem,
                ItemStatus.REPORTED_LOST,
                ItemStatus.POTENTIALLY_FOUND,
                "Earlier event at same timestamp",
                "Campus Admin"
        );
        earlierRecord.setChangedAt(identicalTimestamp);
        earlierRecord = entityManager.persistAndFlush(earlierRecord);

        ItemHistory laterRecord = new ItemHistory(
                savedLostItem,
                ItemStatus.POTENTIALLY_FOUND,
                ItemStatus.VERIFYING_OWNERSHIP,
                "Later event at same timestamp",
                "Campus Admin"
        );
        laterRecord.setChangedAt(identicalTimestamp);
        laterRecord = entityManager.persistAndFlush(laterRecord);

        assertThat(laterRecord.getId()).isGreaterThan(earlierRecord.getId());

        List<ItemHistory> ordered = itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(savedLostItem.getId());
        assertThat(ordered).hasSize(2);
        assertThat(ordered.get(0).getId()).isEqualTo(laterRecord.getId());
        assertThat(ordered.get(1).getId()).isEqualTo(earlierRecord.getId());
    }

    @Test
    @DisplayName("Public zone projection and ItemSpecification.filterPublic agree across all separators and negative cases")
    void publicZoneGeneralizationAndDatabaseFilterAgreeAcrossAllSeparators() {
        Map<String, String> expectedZonesByRawLocation = new LinkedHashMap<>();
        // Required positive cases & all supported separators (, . - / ( ) # : ; \t \r \n)
        expectedZonesByRawLocation.put("reading.hall", "Library Area");
        expectedZonesByRawLocation.put("science\tlab", "Academic & Lab Area");
        expectedZonesByRawLocation.put("sports\ncomplex", "Sports & Recreation Area");
        expectedZonesByRawLocation.put("library/room 204", "Library Area");
        expectedZonesByRawLocation.put("academic-block", "Academic & Lab Area");
        expectedZonesByRawLocation.put("(hostel) room 12", "Hostel & Residential Area");
        expectedZonesByRawLocation.put("gate#1", "Administration & Campus Entrance");
        expectedZonesByRawLocation.put("security:desk 2", "Administration & Campus Entrance");
        expectedZonesByRawLocation.put("cafeteria;counter 3", "Cafeteria & Student Union");
        expectedZonesByRawLocation.put("dorm\rwing", "Hostel & Residential Area");
        expectedZonesByRawLocation.put("dining,hall east", "Cafeteria & Student Union");
        expectedZonesByRawLocation.put("sports ground", "Sports & Recreation Area");
        // Zone precedence case: matches Library Area first, must NOT appear in Academic & Lab Area searches
        expectedZonesByRawLocation.put("Library Science Lab", "Library Area");
        // Required negative / unmapped cases -> Campus Grounds
        expectedZonesByRawLocation.put("ground floor, room 204", "Campus Grounds");
        expectedZonesByRawLocation.put("label counter", "Campus Grounds");
        expectedZonesByRawLocation.put("north courtyard annex 9", "Campus Grounds");

        int idx = 0;
        for (Map.Entry<String, String> entry : expectedZonesByRawLocation.entrySet()) {
            String rawLocation = entry.getKey();
            String expectedZone = entry.getValue();

            assertThat(PublicItemView.generalizeLocation(rawLocation))
                    .as("PublicItemView.generalizeLocation for '%s'", rawLocation)
                    .isEqualTo(expectedZone);

            Item item = new Item();
            item.setTitle("Synthetic Item " + (++idx));
            item.setCategory(ItemCategory.OTHERS);
            item.setDescription("Synthetic description");
            item.setLocation(rawLocation);
            item.setReportType(ReportType.LOST);
            item.setStatus(ItemStatus.REPORTED_LOST);
            item.setReporterName("Reporter");
            item.setDateEvent(LocalDateTime.of(2026, 12, 2, 10, 0).plusMinutes(idx));
            Item persisted = entityManager.persistAndFlush(item);

            PublicItemView projected = PublicItemView.from(persisted);
            assertThat(projected.getLocation()).isEqualTo(expectedZone);
            assertThat(projected.getLocation()).isNotEqualTo(rawLocation);
        }

        List<Item> allPersistedItems = itemRepository.findAll();

        // For every approved campus zone and every alias, DB query matches ONLY items projected to that zone
        for (PublicItemView.CampusZone zone : PublicItemView.getApprovedCampusZones()) {
            List<Long> expectedIdsForZone = allPersistedItems.stream()
                    .filter(i -> zone.publicLabel().equals(PublicItemView.generalizeLocation(i.getLocation())))
                    .map(Item::getId)
                    .toList();
            assertThat(expectedIdsForZone)
                    .as("Expected at least one fixture for zone %s", zone.publicLabel())
                    .isNotEmpty();

            List<Item> byLabel = itemRepository.findAll(
                    ItemSpecification.filterPublic(zone.publicLabel(), null, null, null)
            );
            assertThat(byLabel)
                    .as("DB filterPublic for zone label '%s'", zone.publicLabel())
                    .extracting(Item::getId)
                    .containsExactlyInAnyOrderElementsOf(expectedIdsForZone);
            assertThat(byLabel)
                    .allSatisfy(i -> assertThat(PublicItemView.generalizeLocation(i.getLocation()))
                            .isEqualTo(zone.publicLabel()));

            for (String alias : zone.matchTerms()) {
                List<Item> byAlias = itemRepository.findAll(
                        ItemSpecification.filterPublic(alias, null, null, null)
                );
                assertThat(byAlias)
                        .as("DB filterPublic for alias '%s' of zone '%s'", alias, zone.publicLabel())
                        .allSatisfy(i -> assertThat(PublicItemView.generalizeLocation(i.getLocation()))
                                .isEqualTo(zone.publicLabel()));
            }
        }

        // Searching "Campus Grounds" returns ONLY unmapped/negative cases and excludes ALL approved-zone records
        List<Long> expectedCampusGroundsIds = allPersistedItems.stream()
                .filter(i -> PublicItemView.DEFAULT_CAMPUS_AREA.equals(PublicItemView.generalizeLocation(i.getLocation())))
                .map(Item::getId)
                .toList();
        assertThat(expectedCampusGroundsIds).hasSize(3);

        List<Item> campusGroundsResults = itemRepository.findAll(
                ItemSpecification.filterPublic(PublicItemView.DEFAULT_CAMPUS_AREA, null, null, null)
        );
        assertThat(campusGroundsResults)
                .extracting(Item::getId)
                .containsExactlyInAnyOrderElementsOf(expectedCampusGroundsIds);
        assertThat(campusGroundsResults)
                .allSatisfy(i -> assertThat(PublicItemView.generalizeLocation(i.getLocation()))
                        .isEqualTo(PublicItemView.DEFAULT_CAMPUS_AREA));
    }
}
