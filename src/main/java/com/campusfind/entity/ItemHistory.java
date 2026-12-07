package com.campusfind.entity;

import com.campusfind.enums.ItemStatus;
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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;

/**
 * Audit history entity tracking each state transition and lifecycle event for an item.
 */
@Entity
@Table(name = "item_history", indexes = {
        @Index(name = "idx_history_item_id", columnList = "item_id"),
        @Index(name = "idx_history_changed_at", columnList = "changed_at")
})
public class ItemHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private Item item;

    @NotNull(message = "Previous status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false, length = 30)
    private ItemStatus previousStatus;

    @NotNull(message = "New status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 30)
    private ItemStatus newStatus;

    @Size(max = 500, message = "Remarks cannot exceed 500 characters")
    @Column(name = "remarks", length = 500)
    private String remarks;

    @Size(max = 100, message = "ChangedBy cannot exceed 100 characters")
    @Column(name = "changed_by", nullable = false, length = 100)
    private String changedBy;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;

    public ItemHistory() {
    }

    public ItemHistory(Item item,
                       ItemStatus previousStatus,
                       ItemStatus newStatus,
                       String remarks,
                       String changedBy) {
        this.item = item;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.remarks = remarks;
        this.changedBy = (changedBy != null && !changedBy.isBlank()) ? changedBy : "SYSTEM";
        this.changedAt = LocalDateTime.now();
    }

    @PrePersist
    protected void onCreate() {
        if (this.changedAt == null) {
            this.changedAt = LocalDateTime.now();
        }
        if (this.changedBy == null || this.changedBy.isBlank()) {
            this.changedBy = "SYSTEM";
        }
    }

    // Getters and Setters

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Item getItem() {
        return item;
    }

    public void setItem(Item item) {
        this.item = item;
    }

    public ItemStatus getPreviousStatus() {
        return previousStatus;
    }

    public void setPreviousStatus(ItemStatus previousStatus) {
        this.previousStatus = previousStatus;
    }

    public ItemStatus getNewStatus() {
        return newStatus;
    }

    public void setNewStatus(ItemStatus newStatus) {
        this.newStatus = newStatus;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }

    public String getChangedBy() {
        return changedBy;
    }

    /**
     * Returns a non-PII actor label safe for public and non-admin views.
     * Redacts any email-formatted values in legacy records without mutating
     * stored database data while preserving non-email staff labels.
     */
    @Transient
    public String getPublicChangedBy() {
        if (changedBy == null || changedBy.isBlank()) {
            return "SYSTEM";
        }
        String trimmed = changedBy.trim();
        if (trimmed.contains("@")) {
            if (remarks != null && remarks.toLowerCase(Locale.ROOT).contains("self-recovered")) {
                return "Student Owner";
            }
            return "Verified Account";
        }
        return trimmed;
    }

    public void setChangedBy(String changedBy) {
        this.changedBy = changedBy;
    }

    public LocalDateTime getChangedAt() {
        return changedAt;
    }

    public void setChangedAt(LocalDateTime changedAt) {
        this.changedAt = changedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ItemHistory that = (ItemHistory) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
