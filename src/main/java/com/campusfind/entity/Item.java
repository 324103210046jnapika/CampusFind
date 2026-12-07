package com.campusfind.entity;

import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Core JPA entity representing a reported lost or found item.
 */
@Entity
@Table(name = "items", indexes = {
        @Index(name = "idx_items_status", columnList = "status"),
        @Index(name = "idx_items_report_type", columnList = "report_type"),
        @Index(name = "idx_items_category", columnList = "category"),
        @Index(name = "idx_items_date_event", columnList = "date_event"),
        @Index(name = "idx_items_user_id", columnList = "user_id")
})
public class Item {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Item title is required")
    @Size(max = 150, message = "Item title cannot exceed 150 characters")
    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @NotNull(message = "Category is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 50)
    private ItemCategory category;

    @NotBlank(message = "Description is required")
    @Size(max = 1000, message = "Description cannot exceed 1000 characters")
    @Column(name = "description", nullable = false, length = 1000)
    private String description;

    @NotBlank(message = "Location is required")
    @Size(max = 200, message = "Location cannot exceed 200 characters")
    @Column(name = "location", nullable = false, length = 200)
    private String location;

    @NotNull(message = "Report type is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "report_type", nullable = false, length = 20)
    private ReportType reportType;

    @NotNull(message = "Status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ItemStatus status;

    @Size(max = 200, message = "Custody location cannot exceed 200 characters")
    @Column(name = "custody_location", length = 200)
    private String custodyLocation;

    @NotBlank(message = "Reporter name is required")
    @Size(max = 100, message = "Reporter name cannot exceed 100 characters")
    @Column(name = "reporter_name", nullable = false, length = 100)
    private String reporterName;

    @Email(message = "Reporter email must be a valid email format")
    @Size(max = 100, message = "Reporter email cannot exceed 100 characters")
    @Column(name = "reporter_email", length = 100)
    private String reporterEmail;

    @Size(max = 20, message = "Phone number cannot exceed 20 characters")
    @Column(name = "reporter_phone", length = 20)
    private String reporterPhone;

    @NotNull(message = "Event date is required")
    @PastOrPresent(message = "Event date cannot be in the future")
    @Column(name = "date_event", nullable = false)
    private LocalDateTime dateEvent;

    @Size(max = 50, message = "Primary color cannot exceed 50 characters")
    @Column(name = "primary_color", length = 50)
    private String primaryColor;

    @Size(max = 100, message = "Brand cannot exceed 100 characters")
    @Column(name = "brand", length = 100)
    private String brand;

    @Size(max = 500, message = "Distinguishing features cannot exceed 500 characters")
    @Column(name = "distinguishing_features", length = 500)
    private String distinguishingFeatures;

    @Size(max = 200, message = "Specific location details cannot exceed 200 characters")
    @Column(name = "specific_location_details", length = 200)
    private String specificLocationDetails;

    @Size(max = 255, message = "Image path cannot exceed 255 characters")
    @Column(name = "image_path", length = 255)
    private String imagePath;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User reporter;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("changedAt DESC")
    private List<ItemHistory> histories = new ArrayList<>();

    public Item() {
    }

    public Item(String title,
                ItemCategory category,
                String description,
                String location,
                ReportType reportType,
                ItemStatus status,
                String reporterName,
                LocalDateTime dateEvent) {
        this.title = title;
        this.category = category;
        this.description = description;
        this.location = location;
        this.reportType = reportType;
        this.status = status;
        this.reporterName = reporterName;
        this.dateEvent = dateEvent;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.status == null && this.reportType != null) {
            this.status = (this.reportType == ReportType.LOST)
                    ? ItemStatus.REPORTED_LOST
                    : ItemStatus.REPORTED_FOUND;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public void addHistory(ItemHistory history) {
        histories.add(history);
        history.setItem(this);
    }

    // Getters and Setters

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public void setCategory(ItemCategory category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public ReportType getReportType() {
        return reportType;
    }

    public void setReportType(ReportType reportType) {
        this.reportType = reportType;
    }

    public ItemStatus getStatus() {
        return status;
    }

    public void setStatus(ItemStatus status) {
        this.status = status;
    }

    public String getCustodyLocation() {
        return custodyLocation;
    }

    public void setCustodyLocation(String custodyLocation) {
        this.custodyLocation = custodyLocation;
    }

    public String getReporterName() {
        return reporterName;
    }

    public void setReporterName(String reporterName) {
        this.reporterName = reporterName;
    }

    public String getReporterEmail() {
        return reporterEmail;
    }

    public void setReporterEmail(String reporterEmail) {
        this.reporterEmail = reporterEmail;
    }

    public String getReporterPhone() {
        return reporterPhone;
    }

    public void setReporterPhone(String reporterPhone) {
        this.reporterPhone = reporterPhone;
    }

    public LocalDateTime getDateEvent() {
        return dateEvent;
    }

    public void setDateEvent(LocalDateTime dateEvent) {
        this.dateEvent = dateEvent;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public List<ItemHistory> getHistories() {
        return histories;
    }

    public void setHistories(List<ItemHistory> histories) {
        this.histories = histories;
    }

    public String getPrimaryColor() {
        return primaryColor;
    }

    public void setPrimaryColor(String primaryColor) {
        this.primaryColor = primaryColor;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getDistinguishingFeatures() {
        return distinguishingFeatures;
    }

    public void setDistinguishingFeatures(String distinguishingFeatures) {
        this.distinguishingFeatures = distinguishingFeatures;
    }

    public String getSpecificLocationDetails() {
        return specificLocationDetails;
    }

    public void setSpecificLocationDetails(String specificLocationDetails) {
        this.specificLocationDetails = specificLocationDetails;
    }

    public String getImagePath() {
        return imagePath;
    }

    public void setImagePath(String imagePath) {
        this.imagePath = imagePath;
    }

    public User getReporter() {
        return reporter;
    }

    public void setReporter(User reporter) {
        this.reporter = reporter;
    }

    /**
     * Resolves the effective reporter/owner email address.
     * When {@link #reporter} is present, the linked User is the sole source of truth:
     * returns the linked User's trimmed non-blank email, or {@code null} if null or blank
     * (without falling back to {@link #reporterEmail}). Only when {@link #reporter} is
     * {@code null} does this method fall back to the trimmed non-blank legacy {@link #reporterEmail}.
     */
    @Transient
    public String getEffectiveReporterEmail() {
        if (reporter != null) {
            String linkedEmail = reporter.getEmail();
            return (linkedEmail != null && !linkedEmail.isBlank()) ? linkedEmail.trim() : null;
        }
        return (reporterEmail != null && !reporterEmail.isBlank()) ? reporterEmail.trim() : null;
    }

    /**
     * Checks whether this item belongs to the given authenticated user.
     * Compares user IDs strictly when {@link #reporter} is linked, and falls back
     * to case-insensitive {@link #reporterEmail} matching only for unlinked legacy items.
     */
    @Transient
    public boolean isOwnedBy(Long authenticatedUserId, String authenticatedEmail) {
        if (this.reporter != null) {
            return authenticatedUserId != null
                    && this.reporter.getId() != null
                    && this.reporter.getId().equals(authenticatedUserId);
        }
        return authenticatedEmail != null
                && !authenticatedEmail.isBlank()
                && this.reporterEmail != null
                && !this.reporterEmail.isBlank()
                && this.reporterEmail.equalsIgnoreCase(authenticatedEmail.trim());
    }

    /**
     * Checks if this item has a valid, non-blank reporter email.
     */
    public boolean hasReporterEmail() {
        return getEffectiveReporterEmail() != null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Item item = (Item) o;
        return Objects.equals(id, item.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Item{" +
                "id=" + id +
                ", title='" + title + '\'' +
                ", category=" + category +
                ", reportType=" + reportType +
                ", status=" + status +
                ", dateEvent=" + dateEvent +
                '}';
    }
}
