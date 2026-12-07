package com.campusfind.repository;

import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for Item entities, supporting dynamic specifications
 * and aggregate metric queries.
 */
@Repository
public interface ItemRepository extends JpaRepository<Item, Long>, JpaSpecificationExecutor<Item> {

    long countByReportType(ReportType reportType);

    long countByStatus(ItemStatus status);

    long countByCategory(ItemCategory category);

    @Override
    @EntityGraph(attributePaths = "reporter")
    java.util.Optional<Item> findById(Long id);

    @EntityGraph(attributePaths = "reporter")
    java.util.List<Item> findByReportTypeAndCategory(ReportType reportType, ItemCategory category);

    java.util.List<Item> findTop5ByStatusInOrderByUpdatedAtDesc(java.util.Collection<ItemStatus> statuses);

    @Query("""
            SELECT i FROM Item i
            LEFT JOIN FETCH i.reporter
            WHERE (:userId IS NOT NULL AND i.reporter IS NOT NULL AND i.reporter.id = :userId)
               OR (i.reporter IS NULL AND :normalizedEmail <> '' AND LOWER(i.reporterEmail) = :normalizedEmail)
            ORDER BY i.createdAt DESC
            """)
    java.util.List<Item> findOwnedItemsOrderByCreatedAtDesc(@Param("userId") Long userId,
                                                            @Param("normalizedEmail") String normalizedEmail);

    @Query("""
            SELECT COUNT(i) FROM Item i
            WHERE (:userId IS NOT NULL AND i.reporter IS NOT NULL AND i.reporter.id = :userId)
               OR (i.reporter IS NULL AND :normalizedEmail <> '' AND LOWER(i.reporterEmail) = :normalizedEmail)
            """)
    long countOwnedItems(@Param("userId") Long userId,
                         @Param("normalizedEmail") String normalizedEmail);
}
