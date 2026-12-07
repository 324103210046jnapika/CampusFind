package com.campusfind.entity;

import com.campusfind.enums.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ItemEffectiveEmailTests {

    @Test
    @DisplayName("Linked User with valid email returns linked email rather than stale legacy reporterEmail")
    void linkedUserWithValidEmailReturnsLinkedEmail() {
        User linkedUser = new User("Ananya Sharma", "linked.owner@college.edu", "CS001", "hash", Role.STUDENT);
        Item item = new Item();
        item.setReporter(linkedUser);
        item.setReporterEmail("stale.legacy@college.edu");

        assertThat(item.getEffectiveReporterEmail()).isEqualTo("linked.owner@college.edu");
        assertThat(item.hasReporterEmail()).isTrue();
    }

    @Test
    @DisplayName("Linked User with null email returns null even when legacy reporterEmail is populated")
    void linkedUserWithNullEmailReturnsNullWithoutLegacyFallback() {
        User linkedUser = new User();
        linkedUser.setEmail(null);

        Item item = new Item();
        item.setReporter(linkedUser);
        item.setReporterEmail("old.legacy@college.edu");

        assertThat(item.getEffectiveReporterEmail()).isNull();
        assertThat(item.hasReporterEmail()).isFalse();
    }

    @Test
    @DisplayName("Linked User with blank email returns null even when legacy reporterEmail is populated")
    void linkedUserWithBlankEmailReturnsNullWithoutLegacyFallback() {
        User linkedUser = new User();
        linkedUser.setEmail("   ");

        Item item = new Item();
        item.setReporter(linkedUser);
        item.setReporterEmail("old.legacy@college.edu");

        assertThat(item.getEffectiveReporterEmail()).isNull();
        assertThat(item.hasReporterEmail()).isFalse();
    }

    @Test
    @DisplayName("Unlinked item with valid legacy email returns trimmed legacy email")
    void unlinkedItemWithValidLegacyEmailReturnsTrimmedEmail() {
        Item item = new Item();
        item.setReporter(null);
        item.setReporterEmail("  legacy.student@college.edu  ");

        assertThat(item.getEffectiveReporterEmail()).isEqualTo("legacy.student@college.edu");
        assertThat(item.hasReporterEmail()).isTrue();
    }

    @Test
    @DisplayName("Unlinked item with null or blank legacy email returns null")
    void unlinkedItemWithNullOrBlankLegacyEmailReturnsNull() {
        Item itemWithNull = new Item();
        itemWithNull.setReporter(null);
        itemWithNull.setReporterEmail(null);

        assertThat(itemWithNull.getEffectiveReporterEmail()).isNull();
        assertThat(itemWithNull.hasReporterEmail()).isFalse();

        Item itemWithBlank = new Item();
        itemWithBlank.setReporter(null);
        itemWithBlank.setReporterEmail("   ");

        assertThat(itemWithBlank.getEffectiveReporterEmail()).isNull();
        assertThat(itemWithBlank.hasReporterEmail()).isFalse();
    }
}
