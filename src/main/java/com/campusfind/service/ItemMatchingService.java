package com.campusfind.service;

import com.campusfind.dto.MatchSuggestion;
import com.campusfind.entity.Item;

import java.util.List;

/**
 * Service that performs deterministic, explainable correlation matching
 * between active Lost items and Found items.
 */
public interface ItemMatchingService {

    /**
     * Finds advisory match suggestions for a specific item by ID.
     *
     * @param itemId the ID of the target item
     * @return sorted list of match suggestions (highest score first)
     */
    List<MatchSuggestion> findMatchesForItem(Long itemId);

    /**
     * Finds advisory match suggestions for a target item.
     *
     * @param item the target item
     * @return sorted list of match suggestions (highest score first)
     */
    List<MatchSuggestion> findMatchesForItem(Item item);

    /**
     * Calculates the deterministic match score and explanatory rationale between two items.
     *
     * @param target    the primary item under examination
     * @param candidate a candidate item of the opposite report type
     * @return match suggestion with score and human-readable reasons
     */
    MatchSuggestion calculateMatch(Item target, Item candidate);
}
