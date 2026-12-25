package com.vendora.refund.internal;

import com.vendora.refund.domain.RefundRequest;
import com.vendora.refund.domain.RefundRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface RefundRequestRepository extends JpaRepository<RefundRequest, Long> {

    Page<RefundRequest> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @Query("SELECT r FROM RefundRequest r WHERE r.subOrder.store.id = :storeId ORDER BY r.createdAt DESC")
    Page<RefundRequest> findByStoreIdOrderByCreatedAtDesc(@Param("storeId") Long storeId, Pageable pageable);

    @Query("SELECT COUNT(r) FROM RefundRequest r WHERE r.subOrder.store.id = :storeId AND r.status = :status")
    long countByStoreIdAndStatus(@Param("storeId") Long storeId, @Param("status") RefundRequestStatus status);

    boolean existsByOrderItemIdAndStatusIn(Long orderItemId, List<RefundRequestStatus> statuses);

    @Query("SELECT COUNT(r) FROM RefundRequest r WHERE r.subOrder.id = :subOrderId AND r.status = 'REFUNDED'")
    long countRefundedBySubOrderId(@Param("subOrderId") Long subOrderId);

    @Query("SELECT COALESCE(SUM(r.refundAmount), 0) FROM RefundRequest r WHERE r.subOrder.parentOrder.id = :masterOrderId AND r.status = 'REFUNDED'")
    BigDecimal sumRefundedAmountByMasterOrderId(@Param("masterOrderId") Long masterOrderId);

    @Query("SELECT r.user.id FROM RefundRequest r WHERE r.id = :refundId")
    Optional<Long> findBuyerId(@Param("refundId") Long refundId);

    @Query("SELECT r.subOrder.parentOrder.id FROM RefundRequest r WHERE r.id = :refundId")
    Optional<Long> findMasterOrderId(@Param("refundId") Long refundId);

    /** Money already returned or on its way; the refund being decided must not count itself. */
    @Query("SELECT COALESCE(SUM(r.refundAmount), 0) FROM RefundRequest r WHERE r.subOrder.parentOrder.id = :masterOrderId "
            + "AND r.id <> :refundId AND r.status IN ('REFUNDED', 'APPROVED')")
    BigDecimal sumCommittedAmount(@Param("masterOrderId") Long masterOrderId, @Param("refundId") Long refundId);

    @Query("SELECT r.id FROM RefundRequest r WHERE r.status = 'APPROVED' AND r.processingSince < :before "
            + "AND (r.askedAgainAt IS NULL OR r.askedAgainAt < :before) ORDER BY r.id")
    List<Long> findWaitingSince(@Param("before") LocalDateTime before);

    Page<RefundRequest> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
