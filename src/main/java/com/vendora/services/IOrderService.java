package com.vendora.services;

import com.vendora.dto.request.DtoOrderRequest;
import com.vendora.dto.response.DtoOrder;
import com.vendora.entities.Order;
import com.vendora.entities.OrderItem;
import com.vendora.enums.OrderStatus;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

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

    DtoOrder updateSubOrderStatus(Long subOrderId, OrderStatus status, Long storeId);

    // --- ADM ---
    RestPageableEntity<DtoOrder> findAllOrders(RestPageableRequest request);

    // Helper
    Order findEntityOrderById(Long orderId);

    void processItemRefund(Order order, OrderItem itemToRefund);
}
