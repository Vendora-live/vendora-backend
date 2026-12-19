package com.vendora.checkout.web;

import com.vendora.order.dto.DtoOrder;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestCheckoutController {

    //  --- INDV ---
    RootEntity<DtoOrder> createOrder(UserDetails userDetails, DtoOrderRequest request);

    RootEntity<Void> cancelOrder(Long orderId, UserDetails userDetails);
}
