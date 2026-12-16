package com.vendora.order;

import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.order.dto.DtoOrder;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.order.domain.OrderStatus;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface IOrderService {

    //  --- INDV ---
    DtoOrder createOrder(Long userId, DtoOrderRequest request);

    RestPageableEntity<DtoOrder> findMyOrders(Long userId, RestPageableRequest request);

    DtoOrder findOrderById(Long orderId, Long callerId, boolean isAdmin);

    void cancelOrder(Long orderId, Long userId);

    /** Cancels a still-PENDING order whose payment never came; false if it is no longer PENDING. */
    boolean expireUnpaidOrder(Long orderId);

    // --- CORP ---
    RestPageableEntity<DtoOrder> findOrdersByStoreId(Long storeId, Long userId, RestPageableRequest request);

    // --- ADM ---
    RestPageableEntity<DtoOrder> findAllOrders(RestPageableRequest request);

    // Helper
    Order findEntityOrderById(Long orderId);

    void processItemRefund(Order order, OrderItem itemToRefund);

    Optional<OrderItem> findOrderItemOfUser(Long orderItemId, Long userId);

    boolean hasUserReceivedProduct(Long userId, Long productId);

    boolean hasUserReceivedOrderFromStore(Long userId, Long storeId);

    /** Master orders still PENDING that were placed before the cutoff. */
    List<Order> findUnpaidMasterOrdersBefore(LocalDateTime cutoff);

    List<Order> findAllByStoreId(Long storeId);

    long countSubOrdersByStatus(Long storeId, OrderStatus status);

    BigDecimal sumSubOrderTotalsSince(Long storeId, LocalDateTime since, Collection<OrderStatus> excluded);

    void deleteForUser(Long userId);
}
