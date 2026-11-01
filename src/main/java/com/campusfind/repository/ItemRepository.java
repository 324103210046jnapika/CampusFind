package com.campusfind.repository;

import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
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

    java.util.List<Item> findByReportTypeAndCategory(ReportType reportType, ItemCategory category);

    java.util.List<Item> findTop5ByStatusInOrderByUpdatedAtDesc(java.util.Collection<ItemStatus> statuses);

    java.util.List<Item> findByReporterIdOrReporterEmailIgnoreCaseOrderByCreatedAtDesc(Long userId, String email);

    long countByReporterIdOrReporterEmailIgnoreCase(Long userId, String email);

    long countByReporterIdOrReporterEmailIgnoreCaseAndStatus(Long userId, String email, ItemStatus status);
}
