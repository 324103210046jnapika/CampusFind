package com.campusfind.entity;

import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ItemValidationTests {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    private Item createValidItem() {
        Item item = new Item();
        item.setTitle("Scientific Calculator fx-991EX");
        item.setCategory(ItemCategory.ELECTRONICS);
        item.setDescription("Black Casio calculator left on the 3rd floor CSE lab bench.");
        item.setLocation("CSE Lab 3, Ground Floor");
        item.setReportType(ReportType.LOST);
        item.setStatus(ItemStatus.REPORTED_LOST);
        item.setReporterName("K. Sharma");
        item.setReporterEmail("ksharma@college.edu");
        item.setReporterPhone("9876543210");
        item.setDateEvent(LocalDateTime.now().minusHours(2));
        return item;
    }

    @Test
    @DisplayName("Valid item produces zero constraint violations")
    void validItemPassesValidation() {
        Item item = createValidItem();
        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("Blank item title produces validation error")
    void blankTitleFailsValidation() {
        Item item = createValidItem();
        item.setTitle("   ");

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).isEqualTo("Item title is required");
    }

    @Test
    @DisplayName("Title exceeding 150 characters produces validation error")
    void overlyLongTitleFailsValidation() {
        Item item = createValidItem();
        item.setTitle("A".repeat(151));

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).contains("cannot exceed 150 characters");
    }

    @Test
    @DisplayName("Null category produces validation error")
    void nullCategoryFailsValidation() {
        Item item = createValidItem();
        item.setCategory(null);

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).isEqualTo("Category is required");
    }

    @Test
    @DisplayName("Blank description produces validation error")
    void blankDescriptionFailsValidation() {
        Item item = createValidItem();
        item.setDescription("");

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).isEqualTo("Description is required");
    }

    @Test
    @DisplayName("Blank location produces validation error")
    void blankLocationFailsValidation() {
        Item item = createValidItem();
        item.setLocation("  ");

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).isEqualTo("Location is required");
    }

    @Test
    @DisplayName("Invalid email format produces validation error")
    void invalidEmailFailsValidation() {
        Item item = createValidItem();
        item.setReporterEmail("invalid-email-string");

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).contains("valid email format");
    }

    @Test
    @DisplayName("Future event date produces validation error")
    void futureDateEventFailsValidation() {
        Item item = createValidItem();
        item.setDateEvent(LocalDateTime.now().plusDays(2));

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).contains("cannot be in the future");
    }

    @Test
    @DisplayName("Valid item with populated evidence fields passes validation")
    void validItemWithEvidenceFieldsPassesValidation() {
        Item item = createValidItem();
        item.setBrand("Apple");
        item.setPrimaryColor("Space Gray");
        item.setDistinguishingFeatures("Small scratch near the charging port, red anime sticker on back");
        item.setSpecificLocationDetails("Row 4, Desktop workstation #12");
        item.setImagePath("photos/test-image.jpg");

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("Overly long brand fails validation")
    void overlyLongBrandFailsValidation() {
        Item item = createValidItem();
        item.setBrand("B".repeat(101));

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).contains("Brand cannot exceed 100 characters");
    }

    @Test
    @DisplayName("Overly long primary color fails validation")
    void overlyLongPrimaryColorFailsValidation() {
        Item item = createValidItem();
        item.setPrimaryColor("C".repeat(51));

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).contains("Primary color cannot exceed 50 characters");
    }

    @Test
    @DisplayName("Overly long distinguishing features fails validation")
    void overlyLongDistinguishingFeaturesFailsValidation() {
        Item item = createValidItem();
        item.setDistinguishingFeatures("D".repeat(501));

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).contains("Distinguishing features cannot exceed 500 characters");
    }

    @Test
    @DisplayName("Overly long specific location details fails validation")
    void overlyLongSpecificLocationDetailsFailsValidation() {
        Item item = createValidItem();
        item.setSpecificLocationDetails("L".repeat(201));

        Set<ConstraintViolation<Item>> violations = validator.validate(item);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).contains("Specific location details cannot exceed 200 characters");
    }
}
