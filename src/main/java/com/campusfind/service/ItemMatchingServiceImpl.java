package com.campusfind.service;

import com.campusfind.dto.MatchSuggestion;
import com.campusfind.entity.Item;
import com.campusfind.enums.ReportType;
import com.campusfind.exception.ResourceNotFoundException;
import com.campusfind.repository.ItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Implementation of ItemMatchingService.
 * Executes a deterministic, multi-factor comparison algorithm between Lost and Found reports.
 * Purely advisory; does not mutate database records or enforce automatic status transitions.
 */
@Service
@Transactional(readOnly = true)
public class ItemMatchingServiceImpl implements ItemMatchingService {

    private static final Set<String> LOCATION_STOP_WORDS = Set.of(
            "the", "and", "near", "room", "building", "floor", "hall", "block", "dept",
            "department", "area", "beside", "opposite", "next", "close", "front", "back"
    );

    private static final Set<String> GENERAL_STOP_WORDS = Set.of(
            "the", "and", "with", "from", "that", "this", "some", "item", "lost", "found",
            "have", "left", "bench", "desk", "table", "chair", "inside", "outside"
    );

    private final ItemRepository itemRepository;

    public ItemMatchingServiceImpl(ItemRepository itemRepository) {
        this.itemRepository = itemRepository;
    }

    @Override
    public List<MatchSuggestion> findMatchesForItem(Long itemId) {
        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found with id: " + itemId));
        return findMatchesForItem(item);
    }

    @Override
    public List<MatchSuggestion> findMatchesForItem(Item item) {
        if (item == null || item.getStatus() == null || item.getStatus().isTerminal()) {
            return Collections.emptyList();
        }

        ReportType oppositeType = (item.getReportType() == ReportType.LOST)
                ? ReportType.FOUND
                : ReportType.LOST;

        List<Item> candidates = itemRepository.findByReportTypeAndCategory(oppositeType, item.getCategory());

        return candidates.stream()
                .filter(candidate -> candidate.getId() != null && !candidate.getId().equals(item.getId()))
                .filter(candidate -> candidate.getStatus() != null && !candidate.getStatus().isTerminal())
                .map(candidate -> calculateMatch(item, candidate))
                .filter(match -> match.scorePercentage() >= 35)
                .sorted((m1, m2) -> Integer.compare(m2.scorePercentage(), m1.scorePercentage()))
                .limit(10)
                .collect(Collectors.toList());
    }

    @Override
    public MatchSuggestion calculateMatch(Item target, Item candidate) {
        if (target == null || candidate == null) {
            return new MatchSuggestion(candidate, 0, "LOW", List.of("Invalid comparison operands"));
        }

        // Opposite types check
        if (target.getReportType() == candidate.getReportType()) {
            return new MatchSuggestion(candidate, 0, "LOW", List.of("Cannot match items with the same report type"));
        }

        List<String> reasons = new ArrayList<>();
        int score = 0;

        // 1. Category Compatibility Gate (35 pts)
        if (target.getCategory() == null || candidate.getCategory() == null || target.getCategory() != candidate.getCategory()) {
            return new MatchSuggestion(candidate, 0, "LOW", List.of("Different categories - items incompatible"));
        }
        score += 35;
        reasons.add("Identical Category: " + target.getCategory().getDisplayName());

        // 2. Temporal Proximity (up to 20 pts)
        if (target.getDateEvent() != null && candidate.getDateEvent() != null) {
            Item lostItem = (target.getReportType() == ReportType.LOST) ? target : candidate;
            Item foundItem = (target.getReportType() == ReportType.FOUND) ? target : candidate;

            Duration duration = Duration.between(lostItem.getDateEvent(), foundItem.getDateEvent());
            long hours = duration.toHours();

            // Found reasonable window: from 24h before reported lost up to 14 days after
            if (hours >= -24 && hours <= 48) {
                score += 20;
                long absHours = Math.abs(hours);
                reasons.add(String.format("Incident timestamps occurred within %d hour%s of each other",
                        absHours, absHours == 1 ? "" : "s"));
            } else if (hours >= -48 && hours <= 168) { // within 7 days
                score += 15;
                reasons.add("Incident timestamps occurred within 7 days of each other");
            } else if (hours >= -72 && hours <= 336) { // within 14 days
                score += 10;
                reasons.add("Incident timestamps occurred within 14 days of each other");
            }
        }

        // 3. Location Correlation (up to 20 pts)
        int locationScore = scoreLocationMatch(target, candidate, reasons);
        score += locationScore;

        // 4. Brand & Color Agreement (up to 15 pts)
        int brandColorScore = scoreBrandAndColor(target, candidate, reasons);
        score += brandColorScore;

        // 5. Distinguishing Features & Title Keyword Overlap (up to 10 pts)
        int featureScore = scoreFeaturesAndTitle(target, candidate, reasons);
        score += featureScore;

        int finalScore = Math.min(100, score);
        String confidence = (finalScore >= 75) ? "HIGH" : (finalScore >= 50) ? "MEDIUM" : "LOW";

        return new MatchSuggestion(candidate, finalScore, confidence, reasons);
    }

    private int scoreLocationMatch(Item target, Item candidate, List<String> reasons) {
        String loc1 = (target.getLocation() != null ? target.getLocation() : "") + " "
                + (target.getSpecificLocationDetails() != null ? target.getSpecificLocationDetails() : "");
        String loc2 = (candidate.getLocation() != null ? candidate.getLocation() : "") + " "
                + (candidate.getSpecificLocationDetails() != null ? candidate.getSpecificLocationDetails() : "");

        Set<String> words1 = extractKeywords(loc1, LOCATION_STOP_WORDS, 3);
        Set<String> words2 = extractKeywords(loc2, LOCATION_STOP_WORDS, 3);

        Set<String> intersection = new HashSet<>(words1);
        intersection.retainAll(words2);

        if (intersection.size() >= 2) {
            reasons.add("Strong location correlation: shared keywords " + intersection);
            return 20;
        } else if (intersection.size() == 1) {
            reasons.add("Shared campus location keyword: '" + intersection.iterator().next() + "'");
            return 10;
        }
        return 0;
    }

    private int scoreBrandAndColor(Item target, Item candidate, List<String> reasons) {
        int score = 0;

        // Brand Match (8 pts)
        if (target.getBrand() != null && !target.getBrand().isBlank()
                && candidate.getBrand() != null && !candidate.getBrand().isBlank()) {
            String b1 = target.getBrand().trim().toLowerCase(Locale.ROOT);
            String b2 = candidate.getBrand().trim().toLowerCase(Locale.ROOT);
            if (b1.equals(b2)) {
                score += 8;
                reasons.add("Matching brand: " + target.getBrand().trim());
            } else if (b1.contains(b2) || b2.contains(b1)) {
                score += 5;
                reasons.add("Related brand specification: " + target.getBrand().trim() + " / " + candidate.getBrand().trim());
            }
        }

        // Color Match (7 pts)
        if (target.getPrimaryColor() != null && !target.getPrimaryColor().isBlank()
                && candidate.getPrimaryColor() != null && !candidate.getPrimaryColor().isBlank()) {
            String c1 = target.getPrimaryColor().trim().toLowerCase(Locale.ROOT);
            String c2 = candidate.getPrimaryColor().trim().toLowerCase(Locale.ROOT);
            if (c1.equals(c2)) {
                score += 7;
                reasons.add("Matching primary color: " + target.getPrimaryColor().trim());
            } else if (c1.contains(c2) || c2.contains(c1)) {
                score += 4;
                reasons.add("Compatible color tone: " + target.getPrimaryColor().trim() + " / " + candidate.getPrimaryColor().trim());
            }
        }

        return score;
    }

    private int scoreFeaturesAndTitle(Item target, Item candidate, List<String> reasons) {
        String text1 = (target.getTitle() != null ? target.getTitle() : "") + " "
                + (target.getDistinguishingFeatures() != null ? target.getDistinguishingFeatures() : "");
        String text2 = (candidate.getTitle() != null ? candidate.getTitle() : "") + " "
                + (candidate.getDistinguishingFeatures() != null ? candidate.getDistinguishingFeatures() : "");

        Set<String> words1 = extractKeywords(text1, GENERAL_STOP_WORDS, 4);
        Set<String> words2 = extractKeywords(text2, GENERAL_STOP_WORDS, 4);

        Set<String> intersection = new HashSet<>(words1);
        intersection.retainAll(words2);

        if (!intersection.isEmpty()) {
            int points = Math.min(10, intersection.size() * 5);
            reasons.add("Shared descriptive evidence keywords: " + intersection);
            return points;
        }
        return 0;
    }

    private Set<String> extractKeywords(String text, Set<String> stopWords, int minLength) {
        if (text == null || text.isBlank()) {
            return Collections.emptySet();
        }
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[\\s,;:.\\-_/()\\[\\]]+"))
                .map(String::trim)
                .filter(w -> w.length() >= minLength)
                .filter(w -> !stopWords.contains(w))
                .collect(Collectors.toSet());
    }
}
