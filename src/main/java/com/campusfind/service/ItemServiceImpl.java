package com.campusfind.service;

import com.campusfind.entity.Item;
import com.campusfind.entity.ItemHistory;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.exception.ResourceNotFoundException;
import com.campusfind.repository.ItemHistoryRepository;
import com.campusfind.repository.ItemRepository;
import com.campusfind.repository.ItemSpecification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Production implementation of ItemService encapsulating core business rules,
 * transactional boundaries, and status history tracking.
 */
@Service
@Transactional(readOnly = true)
public class ItemServiceImpl implements ItemService {

    private final ItemRepository itemRepository;
    private final ItemHistoryRepository itemHistoryRepository;
    private final StatusTransitionService statusTransitionService;

    public ItemServiceImpl(ItemRepository itemRepository,
                           ItemHistoryRepository itemHistoryRepository,
                           StatusTransitionService statusTransitionService) {
        this.itemRepository = itemRepository;
        this.itemHistoryRepository = itemHistoryRepository;
        this.statusTransitionService = statusTransitionService;
    }

    @Override
    @Transactional
    public Item reportItem(Item item, String initialRemarks) {
        return reportItem(item, initialRemarks, null);
    }

    @Override
    @Transactional
    public Item reportItem(Item item, String initialRemarks, String actorName) {
        Objects.requireNonNull(item, "Item to report cannot be null");

        // Enforce canonical initial status based on report type
        if (item.getReportType() == ReportType.LOST) {
            item.setStatus(ItemStatus.REPORTED_LOST);
        } else if (item.getReportType() == ReportType.FOUND) {
            item.setStatus(ItemStatus.REPORTED_FOUND);
        }

        // Normalize blank email to null before persisting
        if (item.getReporterEmail() != null) {
            String trimmedEmail = item.getReporterEmail().trim();
            item.setReporterEmail(trimmedEmail.isEmpty() ? null : trimmedEmail);
        }

        Item savedItem = itemRepository.save(item);

        // Record initial history entry
        String remarks = (initialRemarks != null && !initialRemarks.isBlank())
                ? initialRemarks
                : "Initial report registered as " + savedItem.getStatus().getDisplayName();
        String actor;
        if (actorName != null && !actorName.isBlank()) {
            actor = actorName.trim();
        } else if (savedItem.getReporterName() != null && !savedItem.getReporterName().isBlank()) {
            actor = savedItem.getReporterName().trim();
        } else {
            actor = "SYSTEM";
        }

        ItemHistory initialHistory = new ItemHistory(
                savedItem,
                savedItem.getStatus(),
                savedItem.getStatus(),
                remarks,
                actor
        );
        itemHistoryRepository.save(initialHistory);

        return savedItem;
    }

    @Override
    public Item getItemById(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Item ID cannot be null");
        }
        return itemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found with id: " + id));
    }

    @Override
    public Page<Item> searchItems(String keyword,
                                 ReportType reportType,
                                 ItemCategory category,
                                 ItemStatus status,
                                 Pageable pageable) {
        Specification<Item> spec = ItemSpecification.filter(keyword, reportType, category, status);
        return itemRepository.findAll(spec, pageable);
    }

    @Override
    public Page<Item> searchPublicItems(String keyword,
                                        ReportType reportType,
                                        ItemCategory category,
                                        ItemStatus status,
                                        Pageable pageable) {
        Specification<Item> spec = ItemSpecification.filterPublic(keyword, reportType, category, status);
        return itemRepository.findAll(spec, pageable);
    }

    @Override
    @Transactional
    public Item updateItemStatus(Long itemId, ItemStatus newStatus, String remarks, String changedBy) {
        if (itemId == null) {
            throw new IllegalArgumentException("Item ID cannot be null");
        }
        if (newStatus == null) {
            throw new IllegalArgumentException("New status cannot be null");
        }

        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found with id: " + itemId));

        ItemStatus previousStatus = item.getStatus();

        // Validate state machine rules
        statusTransitionService.validateTransition(item.getReportType(), previousStatus, newStatus);

        // Apply new status
        item.setStatus(newStatus);
        Item updatedItem = itemRepository.save(item);

        // Persist history audit record
        String actor = (changedBy != null && !changedBy.isBlank()) ? changedBy : "SYSTEM";
        String auditRemarks = (remarks != null && !remarks.isBlank())
                ? remarks
                : String.format("Status transitioned from '%s' to '%s'",
                previousStatus.getDisplayName(), newStatus.getDisplayName());

        ItemHistory history = new ItemHistory(
                updatedItem,
                previousStatus,
                newStatus,
                auditRemarks,
                actor
        );
        itemHistoryRepository.save(history);

        return updatedItem;
    }

    @Override
    public List<ItemHistory> getItemHistory(Long itemId) {
        if (itemId == null) {
            throw new IllegalArgumentException("Item ID cannot be null");
        }
        // Verify item existence
        if (!itemRepository.existsById(itemId)) {
            throw new ResourceNotFoundException("Item not found with id: " + itemId);
        }
        return itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(itemId);
    }

    @Override
    public long countTotalItems() {
        return itemRepository.count();
    }

    @Override
    public long countByReportType(ReportType reportType) {
        return itemRepository.countByReportType(reportType);
    }

    @Override
    public long countByStatus(ItemStatus status) {
        return itemRepository.countByStatus(status);
    }

    @Override
    public long countByCategory(ItemCategory category) {
        return itemRepository.countByCategory(category);
    }

    @Override
    public List<ItemHistory> getRecentGlobalActivity() {
        return itemHistoryRepository.findTop6ByOrderByChangedAtDesc();
    }

    @Override
    public List<Item> getVerificationQueue() {
        return itemRepository.findTop5ByStatusInOrderByUpdatedAtDesc(
                java.util.Arrays.asList(
                        ItemStatus.VERIFYING_OWNERSHIP,
                        ItemStatus.CLAIMED,
                        ItemStatus.POTENTIALLY_FOUND
                )
        );
    }

    @Override
    public List<Item> getItemsReportedByUser(Long userId, String email) {
        if (userId == null) {
            return List.of();
        }
        return itemRepository.findOwnedItemsOrderByCreatedAtDesc(userId);
    }

    @Override
    public long countItemsReportedByUser(Long userId, String email) {
        if (userId == null) {
            return 0L;
        }
        return itemRepository.countOwnedItems(userId);
    }

    @Override
    public java.util.Map<ItemStatus, Long> getStatusDistribution() {
        java.util.Map<ItemStatus, Long> distribution = new java.util.LinkedHashMap<>();
        for (ItemStatus s : ItemStatus.values()) {
            distribution.put(s, itemRepository.countByStatus(s));
        }
        return distribution;
    }

    @Override
    public java.util.Map<ReportType, Long> getReportTypeDistribution() {
        java.util.Map<ReportType, Long> distribution = new java.util.LinkedHashMap<>();
        for (ReportType rt : ReportType.values()) {
            distribution.put(rt, itemRepository.countByReportType(rt));
        }
        return distribution;
    }
}
