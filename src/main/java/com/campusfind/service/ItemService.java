package com.campusfind.service;

import com.campusfind.entity.Item;
import com.campusfind.entity.ItemHistory;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

/**
 * Service interface defining item lifecycle management and search operations.
 */
public interface ItemService {

    /**
     * Reports a new lost or found item with an initial history entry.
     *
     * @param item           the item to create
     * @param initialRemarks remarks regarding the initial report
     * @return the saved item with generated ID
     */
    Item reportItem(Item item, String initialRemarks);

    /**
     * Reports a new lost or found item with an explicit initial audit actor label.
     *
     * <p>The initial history actor is resolved using the following fallback order:
     * uses {@code actorName} when provided, otherwise uses {@code item.getReporterName()}
     * when available, and otherwise defaults to {@code "SYSTEM"}.
     *
     * @param item           the item to create
     * @param initialRemarks remarks regarding the initial report
     * @param actorName      explicit audit actor performing the intake (may be null or blank)
     * @return the saved item with generated ID
     */
    Item reportItem(Item item, String initialRemarks, String actorName);

    /**
     * Retrieves an item by its persistent identifier.
     *
     * @param id the item ID
     * @return the found item
     * @throws com.campusfind.exception.ResourceNotFoundException if no item exists with the ID
     */
    Item getItemById(Long id);

    /**
     * Searches and filters items dynamically with database-side pagination.
     *
     * @param keyword    text search matching title, description, or location
     * @param reportType filter by LOST or FOUND
     * @param category   filter by ItemCategory
     * @param status     filter by ItemStatus
     * @param pageable   pagination and sorting criteria
     * @return paginated results
     */
    Page<Item> searchItems(String keyword,
                           ReportType reportType,
                           ItemCategory category,
                           ItemStatus status,
                           Pageable pageable);

    /**
     * Searches and filters items using only public catalog fields (title and general location).
     */
    Page<Item> searchPublicItems(String keyword,
                                 ReportType reportType,
                                 ItemCategory category,
                                 ItemStatus status,
                                 Pageable pageable);

    /**
     * Updates an item's status through the validated state machine.
     *
     * @param itemId    identifier of the item
     * @param newStatus proposed new status
     * @param remarks   audit notes or reason for status update
     * @param changedBy identity or role of the user performing the transition
     * @return updated item
     */
    Item updateItemStatus(Long itemId, ItemStatus newStatus, String remarks, String changedBy);

    /**
     * Retrieves the audit history timeline for a specific item.
     *
     * @param itemId the item ID
     * @return list of audit records ordered newest first
     */
    List<ItemHistory> getItemHistory(Long itemId);

    /**
     * Counts all reported items across the system.
     */
    long countTotalItems();

    /**
     * Counts items by report type.
     */
    long countByReportType(ReportType reportType);

    /**
     * Counts items by status.
     */
    long countByStatus(ItemStatus status);

    /**
     * Counts items by category.
     */
    long countByCategory(ItemCategory category);

    /**
     * Retrieves the most recent system-wide audit activity logs.
     */
    List<ItemHistory> getRecentGlobalActivity();

    /**
     * Retrieves items currently undergoing custody review or ownership verification.
     */
    List<Item> getVerificationQueue();

    /**
     * Retrieves items reported by a specific user.
     */
    List<Item> getItemsReportedByUser(Long userId, String email);

    /**
     * Counts items reported by a specific user.
     */
    long countItemsReportedByUser(Long userId, String email);

    /**
     * Returns item count distribution across all ItemStatus states.
     */
    java.util.Map<ItemStatus, Long> getStatusDistribution();

    /**
     * Returns item count distribution across ReportType categories.
     */
    java.util.Map<ReportType, Long> getReportTypeDistribution();
}
