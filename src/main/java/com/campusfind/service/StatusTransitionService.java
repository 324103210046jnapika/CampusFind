package com.campusfind.service;

import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.exception.InvalidStatusTransitionException;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Enforces strict, deterministic lifecycle state machine transitions for items.
 * Distinguishes between LOST and FOUND report lifecycles and rejects invalid
 * or cross-lifecycle status changes.
 */
@Service
public class StatusTransitionService {

    private static final Map<ItemStatus, Set<ItemStatus>> LOST_TRANSITIONS = new EnumMap<>(ItemStatus.class);
    private static final Map<ItemStatus, Set<ItemStatus>> FOUND_TRANSITIONS = new EnumMap<>(ItemStatus.class);

    static {
        // Lost item lifecycle transitions
        LOST_TRANSITIONS.put(ItemStatus.REPORTED_LOST, EnumSet.of(
                ItemStatus.POTENTIALLY_FOUND,
                ItemStatus.VERIFYING_OWNERSHIP,
                ItemStatus.RETURNED,
                ItemStatus.CANCELLED
        ));
        LOST_TRANSITIONS.put(ItemStatus.POTENTIALLY_FOUND, EnumSet.of(
                ItemStatus.VERIFYING_OWNERSHIP,
                ItemStatus.RETURNED,
                ItemStatus.REPORTED_LOST,
                ItemStatus.CANCELLED
        ));
        LOST_TRANSITIONS.put(ItemStatus.VERIFYING_OWNERSHIP, EnumSet.of(
                ItemStatus.RETURNED,
                ItemStatus.REPORTED_LOST,
                ItemStatus.POTENTIALLY_FOUND,
                ItemStatus.CANCELLED
        ));
        LOST_TRANSITIONS.put(ItemStatus.RETURNED, Collections.emptySet());
        LOST_TRANSITIONS.put(ItemStatus.CANCELLED, Collections.emptySet());

        // Found item lifecycle transitions
        FOUND_TRANSITIONS.put(ItemStatus.REPORTED_FOUND, EnumSet.of(
                ItemStatus.CLAIMED,
                ItemStatus.VERIFYING_OWNERSHIP,
                ItemStatus.RETURNED,
                ItemStatus.UNCLAIMED_DISPOSED
        ));
        FOUND_TRANSITIONS.put(ItemStatus.CLAIMED, EnumSet.of(
                ItemStatus.VERIFYING_OWNERSHIP,
                ItemStatus.RETURNED,
                ItemStatus.REPORTED_FOUND
        ));
        FOUND_TRANSITIONS.put(ItemStatus.VERIFYING_OWNERSHIP, EnumSet.of(
                ItemStatus.RETURNED,
                ItemStatus.REPORTED_FOUND,
                ItemStatus.CLAIMED
        ));
        FOUND_TRANSITIONS.put(ItemStatus.RETURNED, Collections.emptySet());
        FOUND_TRANSITIONS.put(ItemStatus.UNCLAIMED_DISPOSED, Collections.emptySet());
    }

    /**
     * Retrieves the set of allowable next statuses for a given item state.
     *
     * @param reportType    the item's report type (LOST or FOUND)
     * @param currentStatus the current status
     * @return an unmodifiable set of allowed target statuses
     */
    public Set<ItemStatus> getAllowedTargetStatuses(ReportType reportType, ItemStatus currentStatus) {
        if (reportType == null || currentStatus == null) {
            return Collections.emptySet();
        }

        Map<ItemStatus, Set<ItemStatus>> transitionTable = (reportType == ReportType.LOST)
                ? LOST_TRANSITIONS
                : FOUND_TRANSITIONS;

        Set<ItemStatus> allowed = transitionTable.get(currentStatus);
        return (allowed != null) ? Collections.unmodifiableSet(allowed) : Collections.emptySet();
    }

    /**
     * Checks whether a proposed status transition is permitted.
     *
     * @param reportType    the report type
     * @param currentStatus the current status
     * @param targetStatus  the proposed target status
     * @return true if allowed; false otherwise
     */
    public boolean isTransitionAllowed(ReportType reportType, ItemStatus currentStatus, ItemStatus targetStatus) {
        if (reportType == null || currentStatus == null || targetStatus == null) {
            return false;
        }
        if (currentStatus == targetStatus) {
            return false;
        }
        return getAllowedTargetStatuses(reportType, currentStatus).contains(targetStatus);
    }

    /**
     * Validates a status transition and throws a detailed business exception if illegal.
     *
     * @param reportType    the item's report type
     * @param currentStatus current status of the item
     * @param targetStatus  proposed new status
     * @throws InvalidStatusTransitionException if transition is rejected
     */
    public void validateTransition(ReportType reportType, ItemStatus currentStatus, ItemStatus targetStatus) {
        if (reportType == null) {
            throw new IllegalArgumentException("Report type cannot be null for status transition validation");
        }
        if (currentStatus == null) {
            throw new IllegalArgumentException("Current status cannot be null for status transition validation");
        }
        if (targetStatus == null) {
            throw new IllegalArgumentException("Target status cannot be null for status transition validation");
        }

        if (currentStatus == targetStatus) {
            throw new InvalidStatusTransitionException(
                    String.format("Item is already in status '%s'", currentStatus),
                    currentStatus, targetStatus, reportType
            );
        }

        // Validate whether target status applies to the report type
        if (targetStatus.getApplicableType() != null && targetStatus.getApplicableType() != reportType) {
            throw new InvalidStatusTransitionException(
                    String.format("Status '%s' is only applicable to %s items, not %s items",
                            targetStatus, targetStatus.getApplicableType(), reportType),
                    currentStatus, targetStatus, reportType
            );
        }

        // Validate terminal status
        if (currentStatus.isTerminal()) {
            throw new InvalidStatusTransitionException(
                    String.format("Cannot transition from terminal status '%s'", currentStatus),
                    currentStatus, targetStatus, reportType
            );
        }

        Set<ItemStatus> allowed = getAllowedTargetStatuses(reportType, currentStatus);
        if (!allowed.contains(targetStatus)) {
            throw new InvalidStatusTransitionException(
                    String.format("Invalid transition for %s item: cannot change status from '%s' to '%s'. Allowed transitions: %s",
                            reportType, currentStatus, targetStatus, allowed),
                    currentStatus, targetStatus, reportType
            );
        }
    }
}
