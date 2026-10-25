package com.campusfind.service;

import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.exception.InvalidStatusTransitionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StatusTransitionServiceTests {

    private StatusTransitionService transitionService;

    @BeforeEach
    void setUp() {
        transitionService = new StatusTransitionService();
    }

    @ParameterizedTest
    @CsvSource({
            "LOST, REPORTED_LOST, POTENTIALLY_FOUND",
            "LOST, REPORTED_LOST, VERIFYING_OWNERSHIP",
            "LOST, REPORTED_LOST, RETURNED",
            "LOST, REPORTED_LOST, CANCELLED",
            "LOST, POTENTIALLY_FOUND, VERIFYING_OWNERSHIP",
            "LOST, POTENTIALLY_FOUND, RETURNED",
            "LOST, POTENTIALLY_FOUND, REPORTED_LOST",
            "LOST, POTENTIALLY_FOUND, CANCELLED",
            "LOST, VERIFYING_OWNERSHIP, RETURNED",
            "LOST, VERIFYING_OWNERSHIP, REPORTED_LOST",
            "LOST, VERIFYING_OWNERSHIP, POTENTIALLY_FOUND",
            "LOST, VERIFYING_OWNERSHIP, CANCELLED"
    })
    @DisplayName("Valid transitions for LOST items succeed")
    void validLostTransitionsSucceed(ReportType type, ItemStatus from, ItemStatus to) {
        assertThat(transitionService.isTransitionAllowed(type, from, to)).isTrue();
        assertThatCode(() -> transitionService.validateTransition(type, from, to))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({
            "FOUND, REPORTED_FOUND, CLAIMED",
            "FOUND, REPORTED_FOUND, VERIFYING_OWNERSHIP",
            "FOUND, REPORTED_FOUND, RETURNED",
            "FOUND, REPORTED_FOUND, UNCLAIMED_DISPOSED",
            "FOUND, CLAIMED, VERIFYING_OWNERSHIP",
            "FOUND, CLAIMED, RETURNED",
            "FOUND, CLAIMED, REPORTED_FOUND",
            "FOUND, VERIFYING_OWNERSHIP, RETURNED",
            "FOUND, VERIFYING_OWNERSHIP, REPORTED_FOUND",
            "FOUND, VERIFYING_OWNERSHIP, CLAIMED"
    })
    @DisplayName("Valid transitions for FOUND items succeed")
    void validFoundTransitionsSucceed(ReportType type, ItemStatus from, ItemStatus to) {
        assertThat(transitionService.isTransitionAllowed(type, from, to)).isTrue();
        assertThatCode(() -> transitionService.validateTransition(type, from, to))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Self-transition is rejected")
    void selfTransitionIsRejected() {
        assertThat(transitionService.isTransitionAllowed(ReportType.LOST, ItemStatus.REPORTED_LOST, ItemStatus.REPORTED_LOST))
                .isFalse();

        assertThatThrownBy(() -> transitionService.validateTransition(
                ReportType.LOST, ItemStatus.REPORTED_LOST, ItemStatus.REPORTED_LOST))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("already in status");
    }

    @Test
    @DisplayName("Transition from terminal status RETURNED is rejected")
    void transitionFromReturnedIsRejected() {
        assertThat(transitionService.isTransitionAllowed(ReportType.LOST, ItemStatus.RETURNED, ItemStatus.REPORTED_LOST))
                .isFalse();

        assertThatThrownBy(() -> transitionService.validateTransition(
                ReportType.LOST, ItemStatus.RETURNED, ItemStatus.REPORTED_LOST))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("terminal status");
    }

    @Test
    @DisplayName("Transition from terminal status CANCELLED is rejected")
    void transitionFromCancelledIsRejected() {
        assertThatThrownBy(() -> transitionService.validateTransition(
                ReportType.LOST, ItemStatus.CANCELLED, ItemStatus.POTENTIALLY_FOUND))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("terminal status");
    }

    @Test
    @DisplayName("Transition from terminal status UNCLAIMED_DISPOSED is rejected")
    void transitionFromDisposedIsRejected() {
        assertThatThrownBy(() -> transitionService.validateTransition(
                ReportType.FOUND, ItemStatus.UNCLAIMED_DISPOSED, ItemStatus.CLAIMED))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("terminal status");
    }

    @Test
    @DisplayName("Cross-lifecycle transition: LOST item cannot transition to CLAIMED")
    void crossLifecycleLostToClaimedIsRejected() {
        assertThat(transitionService.isTransitionAllowed(ReportType.LOST, ItemStatus.REPORTED_LOST, ItemStatus.CLAIMED))
                .isFalse();

        assertThatThrownBy(() -> transitionService.validateTransition(
                ReportType.LOST, ItemStatus.REPORTED_LOST, ItemStatus.CLAIMED))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("only applicable to FOUND");
    }

    @Test
    @DisplayName("Cross-lifecycle transition: FOUND item cannot transition to CANCELLED")
    void crossLifecycleFoundToCancelledIsRejected() {
        assertThat(transitionService.isTransitionAllowed(ReportType.FOUND, ItemStatus.REPORTED_FOUND, ItemStatus.CANCELLED))
                .isFalse();

        assertThatThrownBy(() -> transitionService.validateTransition(
                ReportType.FOUND, ItemStatus.REPORTED_FOUND, ItemStatus.CANCELLED))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("only applicable to LOST");
    }

    @Test
    @DisplayName("Null arguments trigger IllegalArgumentException")
    void nullArgumentsTriggerIllegalArgumentException() {
        assertThatThrownBy(() -> transitionService.validateTransition(null, ItemStatus.REPORTED_LOST, ItemStatus.RETURNED))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> transitionService.validateTransition(ReportType.LOST, null, ItemStatus.RETURNED))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> transitionService.validateTransition(ReportType.LOST, ItemStatus.REPORTED_LOST, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("getAllowedTargetStatuses returns empty set for terminal states")
    void terminalStatesReturnEmptyAllowedSet() {
        Set<ItemStatus> allowedForReturned = transitionService.getAllowedTargetStatuses(ReportType.LOST, ItemStatus.RETURNED);
        assertThat(allowedForReturned).isEmpty();

        Set<ItemStatus> allowedForCancelled = transitionService.getAllowedTargetStatuses(ReportType.LOST, ItemStatus.CANCELLED);
        assertThat(allowedForCancelled).isEmpty();
    }
}
