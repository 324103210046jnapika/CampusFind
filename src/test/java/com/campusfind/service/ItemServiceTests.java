package com.campusfind.service;

import com.campusfind.entity.Item;
import com.campusfind.entity.ItemHistory;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.exception.InvalidStatusTransitionException;
import com.campusfind.exception.ResourceNotFoundException;
import com.campusfind.repository.ItemHistoryRepository;
import com.campusfind.repository.ItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ItemServiceTests {

    @Mock
    private ItemRepository itemRepository;

    @Mock
    private ItemHistoryRepository itemHistoryRepository;

    @Spy
    private StatusTransitionService statusTransitionService = new StatusTransitionService();

    @InjectMocks
    private ItemServiceImpl itemService;

    private Item sampleLostItem;

    @BeforeEach
    void setUp() {
        sampleLostItem = new Item();
        sampleLostItem.setId(101L);
        sampleLostItem.setTitle("Student Identity Card");
        sampleLostItem.setCategory(ItemCategory.IDENTITY_CARDS);
        sampleLostItem.setDescription("CSE Department Student ID card");
        sampleLostItem.setLocation("Mechanical Workshop");
        sampleLostItem.setReportType(ReportType.LOST);
        sampleLostItem.setStatus(ItemStatus.REPORTED_LOST);
        sampleLostItem.setReporterName("R. Sen");
        sampleLostItem.setReporterEmail("rsen@college.edu");
        sampleLostItem.setDateEvent(LocalDateTime.now().minusHours(4));
    }

    @Test
    @DisplayName("reportItem sets default initial status and creates initial history entry")
    void reportItemInitializesStatusAndHistory() {
        when(itemRepository.save(any(Item.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Item reported = itemService.reportItem(sampleLostItem, "Lost during workshop practice");

        assertThat(reported.getStatus()).isEqualTo(ItemStatus.REPORTED_LOST);

        ArgumentCaptor<ItemHistory> historyCaptor = ArgumentCaptor.forClass(ItemHistory.class);
        verify(itemHistoryRepository).save(historyCaptor.capture());

        ItemHistory captured = historyCaptor.getValue();
        assertThat(captured.getItem()).isEqualTo(sampleLostItem);
        assertThat(captured.getPreviousStatus()).isEqualTo(ItemStatus.REPORTED_LOST);
        assertThat(captured.getNewStatus()).isEqualTo(ItemStatus.REPORTED_LOST);
        assertThat(captured.getRemarks()).contains("Lost during workshop practice");
        assertThat(captured.getChangedBy()).isEqualTo("R. Sen");
    }

    @Test
    @DisplayName("getItemById returns item when found")
    void getItemByIdReturnsItem() {
        when(itemRepository.findById(101L)).thenReturn(Optional.of(sampleLostItem));

        Item found = itemService.getItemById(101L);
        assertThat(found).isEqualTo(sampleLostItem);
    }

    @Test
    @DisplayName("getItemById throws ResourceNotFoundException when not found")
    void getItemByIdThrowsNotFound() {
        when(itemRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.getItemById(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");
    }

    @Test
    @DisplayName("getItemById throws IllegalArgumentException when id is null")
    void getItemByIdThrowsOnNullId() {
        assertThatThrownBy(() -> itemService.getItemById(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("updateItemStatus transitions status and records history")
    void updateItemStatusSuccess() {
        when(itemRepository.findById(101L)).thenReturn(Optional.of(sampleLostItem));
        when(itemRepository.save(any(Item.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Item updated = itemService.updateItemStatus(101L, ItemStatus.POTENTIALLY_FOUND, "Matched with security desk entry", "Prof. Das");

        assertThat(updated.getStatus()).isEqualTo(ItemStatus.POTENTIALLY_FOUND);

        ArgumentCaptor<ItemHistory> historyCaptor = ArgumentCaptor.forClass(ItemHistory.class);
        verify(itemHistoryRepository).save(historyCaptor.capture());

        ItemHistory captured = historyCaptor.getValue();
        assertThat(captured.getPreviousStatus()).isEqualTo(ItemStatus.REPORTED_LOST);
        assertThat(captured.getNewStatus()).isEqualTo(ItemStatus.POTENTIALLY_FOUND);
        assertThat(captured.getRemarks()).isEqualTo("Matched with security desk entry");
        assertThat(captured.getChangedBy()).isEqualTo("Prof. Das");
    }

    @Test
    @DisplayName("updateItemStatus throws ResourceNotFoundException if item not found")
    void updateItemStatusThrowsNotFound() {
        when(itemRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.updateItemStatus(999L, ItemStatus.RETURNED, "Remarks", "Admin"))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(itemRepository, never()).save(any());
        verify(itemHistoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateItemStatus rejects invalid transition and does not persist changes")
    void updateItemStatusRejectsInvalidTransition() {
        when(itemRepository.findById(101L)).thenReturn(Optional.of(sampleLostItem));

        // LOST item cannot transition to CLAIMED
        assertThatThrownBy(() -> itemService.updateItemStatus(101L, ItemStatus.CLAIMED, "Invalid", "Admin"))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verify(itemRepository, never()).save(any());
        verify(itemHistoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("getItemHistory returns chronological timeline for valid item")
    void getItemHistoryReturnsTimeline() {
        when(itemRepository.existsById(101L)).thenReturn(true);
        ItemHistory history = new ItemHistory(sampleLostItem, ItemStatus.REPORTED_LOST, ItemStatus.REPORTED_LOST, "Init", "Admin");
        when(itemHistoryRepository.findByItemIdOrderByChangedAtDescIdDesc(101L)).thenReturn(List.of(history));

        List<ItemHistory> result = itemService.getItemHistory(101L);
        assertThat(result).hasSize(1);
    }

    @Test
    @DisplayName("getItemHistory throws ResourceNotFoundException if item does not exist")
    void getItemHistoryThrowsNotFound() {
        when(itemRepository.existsById(999L)).thenReturn(false);

        assertThatThrownBy(() -> itemService.getItemHistory(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("getRecentGlobalActivity delegates to itemHistoryRepository")
    void getRecentGlobalActivityDelegates() {
        ItemHistory history = new ItemHistory(sampleLostItem, ItemStatus.REPORTED_LOST, ItemStatus.POTENTIALLY_FOUND, "Found match", "Officer");
        when(itemHistoryRepository.findTop6ByOrderByChangedAtDesc()).thenReturn(List.of(history));

        List<ItemHistory> result = itemService.getRecentGlobalActivity();
        assertThat(result).hasSize(1);
        verify(itemHistoryRepository).findTop6ByOrderByChangedAtDesc();
    }

    @Test
    @DisplayName("getVerificationQueue delegates to itemRepository with verification statuses")
    void getVerificationQueueDelegates() {
        when(itemRepository.findTop5ByStatusInOrderByUpdatedAtDesc(any())).thenReturn(List.of(sampleLostItem));

        List<Item> result = itemService.getVerificationQueue();
        assertThat(result).hasSize(1);
        verify(itemRepository).findTop5ByStatusInOrderByUpdatedAtDesc(any());
    }
}
