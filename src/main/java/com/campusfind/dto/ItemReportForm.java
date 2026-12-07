package com.campusfind.dto;

import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;

/**
 * Data Transfer Object (DTO) for handling and validating lost/found item submission forms.
 */
public class ItemReportForm {

    @NotBlank(message = "Item title is required")
    @Size(max = 150, message = "Item title cannot exceed 150 characters")
    private String title;

    @NotNull(message = "Category is required")
    private ItemCategory category;

    @NotBlank(message = "Detailed description is required")
    @Size(max = 1000, message = "Description cannot exceed 1000 characters")
    private String description;

    @NotBlank(message = "Incident location is required")
    @Size(max = 200, message = "Location cannot exceed 200 characters")
    private String location;

    @Size(max = 200, message = "Specific location details cannot exceed 200 characters")
    private String specificLocationDetails;

    @Size(max = 100, message = "Brand cannot exceed 100 characters")
    private String brand;

    @Size(max = 50, message = "Primary color cannot exceed 50 characters")
    private String primaryColor;

    @Size(max = 500, message = "Distinguishing features cannot exceed 500 characters")
    private String distinguishingFeatures;

    // Optional photo upload
    private MultipartFile photo;

    // Report type is assigned automatically by the specific reporting endpoint (/lost or /found)
    private ReportType reportType;

    @Size(max = 200, message = "Custody location cannot exceed 200 characters")
    private String custodyLocation;

    @NotBlank(message = "Reporter name is required")
    @Size(max = 100, message = "Reporter name cannot exceed 100 characters")
    private String reporterName;

    @Email(message = "Reporter email must be a valid email format")
    @Size(max = 100, message = "Email cannot exceed 100 characters")
    private String reporterEmail;

    @Size(max = 20, message = "Phone number cannot exceed 20 characters")
    private String reporterPhone;

    @NotNull(message = "Date and approximate time of incident are required")
    @PastOrPresent(message = "Date cannot be in the future")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime dateEvent;

    @Size(max = 500, message = "Initial remarks cannot exceed 500 characters")
    private String initialRemarks;

    public ItemReportForm() {
        this.dateEvent = LocalDateTime.now();
    }

    public ItemReportForm(ReportType reportType) {
        this();
        this.reportType = reportType;
    }

    /**
     * Converts form submission into a persisted domain entity.
     */
    public Item toEntity() {
        Item item = new Item();
        item.setTitle(this.title != null ? this.title.trim() : null);
        item.setCategory(this.category);
        item.setDescription(this.description != null ? this.description.trim() : null);
        item.setLocation(this.location != null ? this.location.trim() : null);
        item.setReportType(this.reportType);
        item.setStatus(this.reportType == ReportType.LOST ? ItemStatus.REPORTED_LOST : ItemStatus.REPORTED_FOUND);
        item.setCustodyLocation(this.custodyLocation != null && !this.custodyLocation.isBlank() ? this.custodyLocation.trim() : null);
        item.setReporterName(this.reporterName != null ? this.reporterName.trim() : null);
        item.setReporterEmail(this.reporterEmail != null && !this.reporterEmail.isBlank() ? this.reporterEmail.trim() : null);
        item.setReporterPhone(this.reporterPhone != null && !this.reporterPhone.isBlank() ? this.reporterPhone.trim() : null);
        item.setDateEvent(this.dateEvent);
        item.setPrimaryColor(this.primaryColor != null && !this.primaryColor.isBlank() ? this.primaryColor.trim() : null);
        item.setBrand(this.brand != null && !this.brand.isBlank() ? this.brand.trim() : null);
        item.setDistinguishingFeatures(this.distinguishingFeatures != null && !this.distinguishingFeatures.isBlank() ? this.distinguishingFeatures.trim() : null);
        item.setSpecificLocationDetails(this.specificLocationDetails != null && !this.specificLocationDetails.isBlank() ? this.specificLocationDetails.trim() : null);
        return item;
    }

    // Getters and Setters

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

    public String getInitialRemarks() {
        return initialRemarks;
    }

    public void setInitialRemarks(String initialRemarks) {
        this.initialRemarks = initialRemarks;
    }

    public String getSpecificLocationDetails() {
        return specificLocationDetails;
    }

    public void setSpecificLocationDetails(String specificLocationDetails) {
        this.specificLocationDetails = specificLocationDetails;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getPrimaryColor() {
        return primaryColor;
    }

    public void setPrimaryColor(String primaryColor) {
        this.primaryColor = primaryColor;
    }

    public String getDistinguishingFeatures() {
        return distinguishingFeatures;
    }

    public void setDistinguishingFeatures(String distinguishingFeatures) {
        this.distinguishingFeatures = distinguishingFeatures;
    }

    public MultipartFile getPhoto() {
        return photo;
    }

    public void setPhoto(MultipartFile photo) {
        this.photo = photo;
    }
}
