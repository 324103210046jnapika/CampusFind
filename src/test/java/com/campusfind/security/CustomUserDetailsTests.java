package com.campusfind.security;

import com.campusfind.entity.User;
import com.campusfind.enums.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CustomUserDetailsTests {

    @Test
    @DisplayName("Persisted principals with the same user ID are equal even when mutable fields differ")
    void persistedPrincipalsEqualByStableIdIgnoringMutableFields() {
        User first = new User("Alice A", "alice.old@college.edu", "101", "hash1", Role.STUDENT);
        first.setId(42L);
        User second = new User("Alice B", "alice.new@college.edu", "202", "hash2", Role.STUDENT);
        second.setId(42L);

        CustomUserDetails principalA = new CustomUserDetails(first);
        CustomUserDetails principalB = new CustomUserDetails(second);

        assertThat(principalA).isEqualTo(principalB);
        assertThat(principalB).isEqualTo(principalA);
        assertThat(principalA.hashCode()).isEqualTo(principalB.hashCode());
    }

    @Test
    @DisplayName("Persisted principals with different user IDs are never equal")
    void persistedPrincipalsWithDifferentIdsNotEqual() {
        User first = new User("Same Name", "same@college.edu", "101", "hash", Role.STUDENT);
        first.setId(1L);
        User second = new User("Same Name", "same@college.edu", "101", "hash", Role.STUDENT);
        second.setId(2L);

        CustomUserDetails principalA = new CustomUserDetails(first);
        CustomUserDetails principalB = new CustomUserDetails(second);

        assertThat(principalA).isNotEqualTo(principalB);
    }

    @Test
    @DisplayName("Transient unsaved principals with null IDs are only equal to themselves")
    void transientPrincipalsNotEqualAcrossDistinctInstances() {
        User unsavedOne = new User("Temp", "temp@college.edu", "101", "hash", Role.STUDENT);
        User unsavedTwo = new User("Temp", "temp@college.edu", "101", "hash", Role.STUDENT);
        User saved = new User("Temp", "temp@college.edu", "101", "hash", Role.STUDENT);
        saved.setId(7L);

        CustomUserDetails p1 = new CustomUserDetails(unsavedOne);
        CustomUserDetails p2 = new CustomUserDetails(unsavedTwo);
        CustomUserDetails pSaved = new CustomUserDetails(saved);

        assertThat(p1).isEqualTo(p1);
        assertThat(p1.hashCode()).isEqualTo(p1.hashCode());
        assertThat(p1).isNotEqualTo(p2);
        assertThat(p1).isNotEqualTo(pSaved);
        assertThat(pSaved).isNotEqualTo(p1);
        assertThat(p1).isNotEqualTo(null);
        assertThat(p1).isNotEqualTo("not-a-principal");
    }
}
