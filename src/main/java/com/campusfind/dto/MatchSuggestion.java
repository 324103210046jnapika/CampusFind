package com.campusfind.dto;

import com.campusfind.entity.Item;
import com.campusfind.enums.ReportType;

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

    /**
     * Resolves the LOST report in the matching pair (either the current item being viewed or the candidate).
     */
    public Item getLostItem(Item currentItem) {
        if (currentItem != null && currentItem.getReportType() == ReportType.LOST) {
            return currentItem;
        }
        if (candidateItem != null && candidateItem.getReportType() == ReportType.LOST) {
            return candidateItem;
        }
        return null;
    }

    /**
     * Resolves the FOUND report in the matching pair (either the current item being viewed or the candidate).
     */
    public Item getFoundItem(Item currentItem) {
        if (currentItem != null && currentItem.getReportType() == ReportType.FOUND) {
            return currentItem;
        }
        if (candidateItem != null && candidateItem.getReportType() == ReportType.FOUND) {
            return candidateItem;
        }
        return null;
    }

    /**
     * Checks if the student owner of the lost report has a registered, non-blank email address.
     */
    public boolean hasOwnerEmail(Item currentItem) {
        Item lost = getLostItem(currentItem);
        return lost != null && lost.hasReporterEmail();
    }

    /**
     * Returns the registered email address of the student owner of the lost report,
     * preferring any linked User account and falling back to legacy reporterEmail.
     */
    public String getOwnerEmail(Item currentItem) {
        Item lost = getLostItem(currentItem);
        return (lost != null) ? lost.getEffectiveReporterEmail() : null;
    }
}
