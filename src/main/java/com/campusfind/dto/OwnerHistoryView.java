package com.campusfind.dto;

import com.campusfind.entity.ItemHistory;
import com.campusfind.enums.ItemStatus;

import java.time.LocalDateTime;

/**
 * Owner-safe projection of an {@link ItemHistory} entry for verified item owners.
 * Exposes lifecycle status transitions, timestamps, and generic non-identifying
 * actor labels while excluding emails, personal staff names, raw administrative
 * remarks, and verification proof notes.
 */
public record OwnerHistoryView(
        ItemStatus previousStatus,
        ItemStatus newStatus,
        LocalDateTime changedAt,
        String actorLabel,
        String statusSummary
) {

    public static final String STUDENT_OWNER_ACTOR_LABEL = "Student Owner";
    public static final String CAMPUS_ADMIN_ACTOR_LABEL = "Campus Admin";

    /**
     * Converts a stored {@link ItemHistory} entity into an owner-safe projection
     * without mutating the underlying database record.
     */
    public static OwnerHistoryView from(ItemHistory history) {
        if (history == null) {
            return null;
        }
        return new OwnerHistoryView(
                history.getPreviousStatus(),
                history.getNewStatus(),
                history.getChangedAt(),
                resolveOwnerSafeActorLabel(history),
                buildSafeTransitionSummary(history.getPreviousStatus(), history.getNewStatus())
        );
    }

    private static String resolveOwnerSafeActorLabel(ItemHistory history) {
        String changedBy = history.getChangedBy();
        if (changedBy != null && STUDENT_OWNER_ACTOR_LABEL.equalsIgnoreCase(changedBy.trim())) {
            return STUDENT_OWNER_ACTOR_LABEL;
        }
        return CAMPUS_ADMIN_ACTOR_LABEL;
    }

    private static String buildSafeTransitionSummary(ItemStatus previousStatus, ItemStatus newStatus) {
        if (newStatus == null) {
            return "Status updated";
        }
        if (previousStatus == null || previousStatus == newStatus) {
            return "Report registered as " + newStatus.getDisplayName();
        }
        return String.format("Status updated from %s to %s",
                previousStatus.getDisplayName(),
                newStatus.getDisplayName());
    }

    public ItemStatus getPreviousStatus() {
        return previousStatus;
    }

    public ItemStatus getNewStatus() {
        return newStatus;
    }

    public LocalDateTime getChangedAt() {
        return changedAt;
    }

    public String getActorLabel() {
        return actorLabel;
    }

    public String getStatusSummary() {
        return statusSummary;
    }
}
