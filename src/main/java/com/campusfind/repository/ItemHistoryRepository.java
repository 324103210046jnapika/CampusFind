package com.campusfind.repository;

import com.campusfind.entity.Item;
import com.campusfind.entity.ItemHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Spring Data JPA repository for tracking immutable item lifecycle history records.
 */
@Repository
public interface ItemHistoryRepository extends JpaRepository<ItemHistory, Long> {

    List<ItemHistory> findByItemIdOrderByChangedAtDescIdDesc(Long itemId);

    List<ItemHistory> findByItemOrderByChangedAtDesc(Item item);

    List<ItemHistory> findTop6ByOrderByChangedAtDesc();
}
