package com.campusfind.dto;

import com.campusfind.enums.ItemStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Data Transfer Object for processing and validating status transition requests.
 */
public class ItemStatusUpdateForm {

    @NotNull(message = "Target status is required")
    private ItemStatus newStatus;

    @Size(max = 500, message = "Remarks cannot exceed 500 characters")
    private String remarks;

    @NotBlank(message = "Changed-by operator name is required")
    @Size(max = 100, message = "Changed-by cannot exceed 100 characters")
    private String changedBy;

    @Size(max = 100, message = "Verification proof type cannot exceed 100 characters")
    private String verificationProofType;

    public ItemStatusUpdateForm() {
    }

    public ItemStatusUpdateForm(ItemStatus newStatus, String remarks, String changedBy) {
        this.newStatus = newStatus;
        this.remarks = remarks;
        this.changedBy = changedBy;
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

    public void setChangedBy(String changedBy) {
        this.changedBy = changedBy;
    }

    public String getVerificationProofType() {
        return verificationProofType;
    }

    public void setVerificationProofType(String verificationProofType) {
        this.verificationProofType = verificationProofType;
    }
}
