package com.vendora.repositories;

import com.vendora.entities.Order;
import com.vendora.enums.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    Page<Order> findByUserIdAndParentOrderIsNullOrderByOrderDateDesc(Long userId, Pageable pageable);

    Page<Order> findByStoreIdOrderByOrderDateDesc(Long storeId, Pageable pageable);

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
    java.util.Optional<com.vendora.entities.OrderItem> findOrderItemByIdAndUserId(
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
