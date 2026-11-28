package com.campusfind.service;

import com.campusfind.dto.MatchSuggestion;
import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.repository.ItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ItemMatchingServiceTests {

    @Mock
    private ItemRepository itemRepository;

    private ItemMatchingServiceImpl matchingService;

    @BeforeEach
    void setUp() {
        matchingService = new ItemMatchingServiceImpl(itemRepository);
    }

    private Item createLostItem() {
        Item item = new Item();
        item.setId(1L);
        item.setTitle("MacBook Pro 14 M2");
        item.setCategory(ItemCategory.ELECTRONICS);
        item.setDescription("Silver MacBook in dark blue case");
        item.setLocation("Central Library, 2nd Floor");
        item.setSpecificLocationDetails("Silent study cubicle #14");
        item.setReportType(ReportType.LOST);
        item.setStatus(ItemStatus.REPORTED_LOST);
        item.setBrand("Apple");
        item.setPrimaryColor("Silver");
        item.setDistinguishingFeatures("Sticker of GitHub Octocat on top lid");
        item.setReporterName("A. Patel");
        item.setDateEvent(LocalDateTime.now().minusHours(4));
        return item;
    }

    private Item createFoundItem() {
        Item item = new Item();
        item.setId(2L);
        item.setTitle("Silver Apple Laptop");
        item.setCategory(ItemCategory.ELECTRONICS);
        item.setDescription("Found on table in library reading room");
        item.setLocation("Central Library, 2nd Floor");
        item.setSpecificLocationDetails("Desk near study area");
        item.setReportType(ReportType.FOUND);
        item.setStatus(ItemStatus.REPORTED_FOUND);
        item.setBrand("Apple");
        item.setPrimaryColor("Silver");
        item.setDistinguishingFeatures("Has an Octocat sticker");
        item.setReporterName("Library Staff");
        item.setDateEvent(LocalDateTime.now().minusHours(2));
        return item;
    }

    @Test
    @DisplayName("Perfect match produces high score (>=75%) and HIGH confidence")
    void perfectMatchProducesHighScore() {
        Item lost = createLostItem();
        Item found = createFoundItem();

        MatchSuggestion match = matchingService.calculateMatch(lost, found);

        assertThat(match.scorePercentage()).isGreaterThanOrEqualTo(75);
        assertThat(match.confidenceLevel()).isEqualTo("HIGH");
        assertThat(match.isHighConfidence()).isTrue();
        assertThat(match.matchReasons()).anyMatch(r -> r.contains("Identical Category: Electronics"));
        assertThat(match.matchReasons()).anyMatch(r -> r.contains("Matching brand: Apple"));
        assertThat(match.matchReasons()).anyMatch(r -> r.contains("Matching primary color: Silver"));
        assertThat(match.matchReasons()).anyMatch(r -> r.contains("location"));
    }

    @Test
    @DisplayName("Divergent categories produce zero score and low confidence")
    void divergentCategoriesProduceZeroScore() {
        Item lost = createLostItem();
        Item found = createFoundItem();
        found.setCategory(ItemCategory.BOOKS_STATIONERY);

        MatchSuggestion match = matchingService.calculateMatch(lost, found);

        assertThat(match.scorePercentage()).isEqualTo(0);
        assertThat(match.confidenceLevel()).isEqualTo("LOW");
        assertThat(match.matchReasons()).anyMatch(r -> r.contains("Different categories"));
    }

    @Test
    @DisplayName("Same report type (e.g. LOST vs LOST) is rejected")
    void sameReportTypeIsRejected() {
        Item lost1 = createLostItem();
        Item lost2 = createLostItem();
        lost2.setId(3L);

        MatchSuggestion match = matchingService.calculateMatch(lost1, lost2);

        assertThat(match.scorePercentage()).isEqualTo(0);
        assertThat(match.matchReasons()).anyMatch(r -> r.contains("same report type"));
    }

    @Test
    @DisplayName("Partial match produces medium score and MEDIUM confidence")
    void partialMatchProducesMediumConfidence() {
        Item lost = createLostItem();
        Item found = createFoundItem();

        // Change brand, color, location, and features
        found.setBrand("Dell");
        found.setPrimaryColor("Black");
        found.setLocation("Auditorium Complex");
        found.setSpecificLocationDetails("Rear exit doors");
        found.setDistinguishingFeatures("No visible marks");

        MatchSuggestion match = matchingService.calculateMatch(lost, found);

        // Retains Category (35) + Close Temporal (20) = 55
        assertThat(match.scorePercentage()).isBetween(50, 74);
        assertThat(match.confidenceLevel()).isEqualTo("MEDIUM");
        assertThat(match.isMediumConfidence()).isTrue();
    }

    @Test
    @DisplayName("findMatchesForItem excludes terminal items and sorts highest score first")
    void findMatchesExcludesTerminalItemsAndSorts() {
        Item lost = createLostItem();

        Item foundGood = createFoundItem();
        foundGood.setId(10L);

        Item foundPartial = createFoundItem();
        foundPartial.setId(11L);
        foundPartial.setBrand("Asus");
        foundPartial.setPrimaryColor("Gray");

        Item foundTerminal = createFoundItem();
        foundTerminal.setId(12L);
        foundTerminal.setStatus(ItemStatus.RETURNED); // Terminal

        when(itemRepository.findByReportTypeAndCategory(ReportType.FOUND, ItemCategory.ELECTRONICS))
                .thenReturn(List.of(foundPartial, foundTerminal, foundGood));

        List<MatchSuggestion> matches = matchingService.findMatchesForItem(lost);

        // Terminal item (id 12) must be excluded
        assertThat(matches).extracting(m -> m.candidateItem().getId())
                .doesNotContain(12L);

        // Higher scoring item (foundGood) should be first
        assertThat(matches).hasSize(2);
        assertThat(matches.get(0).candidateItem().getId()).isEqualTo(10L);
        assertThat(matches.get(1).candidateItem().getId()).isEqualTo(11L);
        assertThat(matches.get(0).scorePercentage()).isGreaterThan(matches.get(1).scorePercentage());
    }

    @Test
    @DisplayName("MatchSuggestion resolves owner email when current item is FOUND and candidate is LOST")
    void resolvesOwnerEmailWhenTargetIsFoundAndCandidateIsLost() {
        Item foundTarget = createFoundItem();
        foundTarget.setId(20L);
        foundTarget.setTitle("Found ThinkPad T14");
        foundTarget.setCustodyLocation("Gate 1 Security Desk");
        foundTarget.setReporterEmail("finder@college.edu");

        Item lostCandidate = createLostItem();
        lostCandidate.setId(10L);
        lostCandidate.setTitle("Lost Lenovo ThinkPad");
        lostCandidate.setReporterName("Ananya Sharma");
        lostCandidate.setReporterEmail("ananya@college.edu");

        MatchSuggestion suggestion = new MatchSuggestion(lostCandidate, 90, "HIGH", List.of("Category match"));

        assertThat(suggestion.hasOwnerEmail(foundTarget)).isTrue();
        assertThat(suggestion.getOwnerEmail(foundTarget)).isEqualTo("ananya@college.edu");
    }

    @Test
    @DisplayName("MatchSuggestion resolves owner email when current item is LOST and candidate is FOUND")
    void resolvesOwnerEmailWhenTargetIsLostAndCandidateIsFound() {
        Item lostTarget = createLostItem();
        lostTarget.setId(10L);
        lostTarget.setTitle("Lost Lenovo ThinkPad");
        lostTarget.setReporterName("Ananya Sharma");
        lostTarget.setReporterEmail("ananya@college.edu");

        Item foundCandidate = createFoundItem();
        foundCandidate.setId(20L);
        foundCandidate.setTitle("Found ThinkPad T14");
        foundCandidate.setCustodyLocation("Main Library Desk");

        MatchSuggestion suggestion = new MatchSuggestion(foundCandidate, 90, "HIGH", List.of("Category match"));

        assertThat(suggestion.hasOwnerEmail(lostTarget)).isTrue();
        assertThat(suggestion.getOwnerEmail(lostTarget)).isEqualTo("ananya@college.edu");
    }

    @Test
    @DisplayName("MatchSuggestion handles missing owner email safely")
    void contactOwnerHandlesMissingEmailSafely() {
        Item foundTarget = createFoundItem();
        foundTarget.setId(20L);

        Item lostCandidate = createLostItem();
        lostCandidate.setId(10L);
        lostCandidate.setReporterEmail(null);

        MatchSuggestion suggestionNull = new MatchSuggestion(lostCandidate, 80, "MEDIUM", List.of("Category"));
        assertThat(suggestionNull.hasOwnerEmail(foundTarget)).isFalse();
        assertThat(suggestionNull.getOwnerEmail(foundTarget)).isNull();

        lostCandidate.setReporterEmail("   ");
        MatchSuggestion suggestionBlank = new MatchSuggestion(lostCandidate, 80, "MEDIUM", List.of("Category"));
        assertThat(suggestionBlank.hasOwnerEmail(foundTarget)).isFalse();
        assertThat(suggestionBlank.getOwnerEmail(foundTarget)).isNull();
    }

    @Test
    @DisplayName("Item hasReporterEmail verifies presence of valid reporter email")
    void itemHasReporterEmailVerification() {
        Item lost = createLostItem();
        lost.setId(5L);
        lost.setReporterEmail("raman@college.edu");

        assertThat(lost.hasReporterEmail()).isTrue();

        lost.setReporterEmail("   ");
        assertThat(lost.hasReporterEmail()).isFalse();

        lost.setReporterEmail(null);
        assertThat(lost.hasReporterEmail()).isFalse();
    }
}
