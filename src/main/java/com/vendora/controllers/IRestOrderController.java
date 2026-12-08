package com.vendora.controllers;

import com.vendora.dto.request.DtoOrderRequest;
import com.vendora.dto.response.DtoOrder;
import com.vendora.enums.OrderStatus;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestOrderController {

    //  --- INDV ---
    RootEntity<DtoOrder> createOrder(UserDetails userDetails, DtoOrderRequest request);

    RootEntity<RestPageableEntity<DtoOrder>> findMyOrders(UserDetails userDetails, RestPageableRequest request);

    RootEntity<DtoOrder> findOrderById(Long orderId, UserDetails userDetails);

    RootEntity<Void> cancelOrder(Long orderId, UserDetails userDetails);

    // --- CORP ---
    RootEntity<RestPageableEntity<DtoOrder>> findOrdersByStoreId(Long storeId, UserDetails userDetails, RestPageableRequest request);

    RootEntity<DtoOrder> updateSubOrderStatus(Long subOrderId, OrderStatus status, Long storeId);

    // --- ADM ---
    RootEntity<RestPageableEntity<DtoOrder>> findAllOrders(RestPageableRequest request);
}
