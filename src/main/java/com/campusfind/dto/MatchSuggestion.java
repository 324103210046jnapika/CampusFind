package com.campusfind.dto;

import com.campusfind.entity.Item;

import java.util.List;

/**
 * Advisory recommendation representing a potential match between a lost item and a found item.
 * Purely advisory; does not mutate database records or enforce automatic status changes.
 */
public record MatchSuggestion(
        Item candidateItem,
        int scorePercentage,
        String confidenceLevel, // "HIGH", "MEDIUM", "LOW"
        List<String> matchReasons
) {
    public boolean isHighConfidence() {
        return "HIGH".equalsIgnoreCase(confidenceLevel);
    }

    public boolean isMediumConfidence() {
        return "MEDIUM".equalsIgnoreCase(confidenceLevel);
    }
}
