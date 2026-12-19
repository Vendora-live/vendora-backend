package com.vendora.order.internal;

import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    /** Row lock: payment completion, cancel and expiry of one order queue here and see each other's result. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    Page<Order> findByUserIdAndParentOrderIsNullOrderByOrderDateDesc(Long userId, Pageable pageable);

    Page<Order> findByStoreIdOrderByOrderDateDesc(Long storeId, Pageable pageable);

    long countByStoreIdAndParentOrderIsNotNullAndStatus(Long storeId, OrderStatus status);

    @Query("SELECT COALESCE(SUM(o.grandTotal), 0) FROM Order o WHERE o.store.id = :storeId AND o.parentOrder IS NOT NULL AND o.orderDate >= :since AND o.status NOT IN :excluded")
    BigDecimal sumSubOrderTotalsSince(@Param("storeId") Long storeId, @Param("since") LocalDateTime since,
                                      @Param("excluded") Collection<OrderStatus> excluded);

    // For Analytics
    List<Order> findAllByStoreId(Long storeId);

    List<Order> findByParentOrderId(Long parentOrderId);

    /** Unpaid-order expiry: master orders still in [status] placed before [cutoff]. */
    List<Order> findByStatusAndParentOrderIsNullAndOrderDateBefore(OrderStatus status, java.time.LocalDateTime cutoff);

    @Query("SELECT COUNT(o) > 0 FROM Order o JOIN o.orderItems oi WHERE o.user.id = :userId AND oi.product.id = :productId AND o.status = :status")
    boolean hasUserPurchasedAndReceivedProduct(@Param("userId") Long userId, @Param("productId") Long productId, @Param("status") OrderStatus orderStatus);

    @Query("SELECT COUNT(o) > 0 FROM Order o WHERE o.user.id = :userId AND o.store.id = :storeId AND o.status = :status AND o.parentOrder IS NOT NULL")
    boolean hasUserReceivedOrderFromStore(@Param("userId") Long userId, @Param("storeId") Long storeId, @Param("status") OrderStatus status);

    @Query("SELECT oi FROM OrderItem oi WHERE oi.id = :orderItemId AND oi.order.user.id = :userId")
    java.util.Optional<com.vendora.order.domain.OrderItem> findOrderItemByIdAndUserId(
            @Param("orderItemId") Long orderItemId, @Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM OrderItem oi WHERE oi.order.user.id = :userId")
    void deleteOrderItemsByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM Order o WHERE o.user.id = :userId AND o.parentOrder IS NOT NULL")
    void deleteSubOrdersByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM Order o WHERE o.user.id = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);
}
