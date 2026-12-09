package com.campusfind.dto;

import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Server-enforced catalog entry DTO that restricts untrusted user-entered titles,
 * exact locations, exact incident times, descriptions, physical evidence, custody points,
 * and micro-location fields to administrators and verified item owners.
 */
public record CatalogItemView(
        Long id,
        String title,
        ItemCategory category,
        String location,
        LocalDate eventDate,
        LocalDateTime exactDateEvent,
        ReportType reportType,
        ItemStatus status,
        String safeSummary,
        boolean fullDetailsVisible,
        String description,
        String brand,
        String primaryColor,
        String custodyLocation,
        String specificLocationDetails,
        String imagePath
) {

    /**
     * Builds a catalog entry tailored to the caller's authorization.
     */
    public static CatalogItemView forViewer(Item item, boolean canViewFullDetails) {
        if (item == null) {
            return null;
        }
        LocalDate eventDate = item.getDateEvent() != null ? item.getDateEvent().toLocalDate() : null;
        String safeSummary = PublicItemView.buildSafeSummary(item);
        if (!canViewFullDetails) {
            return new CatalogItemView(
                    item.getId(),
                    PublicItemView.buildPublicTitle(item),
                    item.getCategory(),
                    PublicItemView.generalizeLocation(item.getLocation()),
                    eventDate,
                    null,
                    item.getReportType(),
                    item.getStatus(),
                    safeSummary,
                    false,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null
            );
        }
        return new CatalogItemView(
                item.getId(),
                item.getTitle(),
                item.getCategory(),
                item.getLocation(),
                eventDate,
                item.getDateEvent(),
                item.getReportType(),
                item.getStatus(),
                safeSummary,
                true,
                item.getDescription(),
                item.getBrand(),
                item.getPrimaryColor(),
                item.getCustodyLocation(),
                item.getSpecificLocationDetails(),
                item.getImagePath()
        );
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public String getLocation() {
        return location;
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public LocalDateTime getExactDateEvent() {
        return exactDateEvent;
    }

    public ReportType getReportType() {
        return reportType;
    }

    public ItemStatus getStatus() {
        return status;
    }

    public String getSafeSummary() {
        return safeSummary;
    }

    public boolean isFullDetailsVisible() {
        return fullDetailsVisible;
    }

    public String getDescription() {
        return description;
    }

    public String getBrand() {
        return brand;
    }

    public String getPrimaryColor() {
        return primaryColor;
    }

    public String getCustodyLocation() {
        return custodyLocation;
    }

    public String getSpecificLocationDetails() {
        return specificLocationDetails;
    }

    public String getImagePath() {
        return imagePath;
    }
}
