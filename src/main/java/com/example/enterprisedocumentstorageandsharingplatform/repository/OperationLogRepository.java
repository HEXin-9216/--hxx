package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.OperationLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface OperationLogRepository extends JpaRepository<OperationLog, Long>, JpaSpecificationExecutor<OperationLog> {

    // Login logs
    Page<OperationLog> findByOperationTypeOrderByCreatedAtDesc(String operationType, Pageable pageable);

    // File operation logs
    Page<OperationLog> findByTargetTypeAndOperationTypeOrderByCreatedAtDesc(String targetType, String operationType, Pageable pageable);

    // All logs ordered
    Page<OperationLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    // By user
    Page<OperationLog> findByUserIdOrderByCreatedAtDesc(Integer userId, Pageable pageable);

    // By user + type
    Page<OperationLog> findByUserIdAndOperationTypeOrderByCreatedAtDesc(Integer userId, String operationType, Pageable pageable);

    // Date range
    Page<OperationLog> findByCreatedAtBetweenOrderByCreatedAtDesc(LocalDateTime start, LocalDateTime end, Pageable pageable);

    // Anomaly logs: failed logins + high-risk operations
    @Query("SELECT o FROM OperationLog o WHERE o.result = 'FAILURE' OR o.operationType IN ('FILE_DELETE', 'PERMISSION_CHANGE', 'USER_LOCK') ORDER BY o.createdAt DESC")
    Page<OperationLog> findAnomalyLogs(Pageable pageable);

    // Count anomaly logs
    long countByResult(String result);

    // Count by operation type in date range
    @Query("SELECT COUNT(o) FROM OperationLog o WHERE o.operationType = :type AND o.createdAt BETWEEN :start AND :end")
    long countByTypeAndDateRange(@Param("type") String type, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    // Keyword search in detail or target
    @Query("SELECT o FROM OperationLog o WHERE o.detail LIKE %:keyword% OR o.targetType LIKE %:keyword% ORDER BY o.createdAt DESC")
    Page<OperationLog> searchByKeyword(@Param("keyword") String keyword, Pageable pageable);
}
