package com.vendora.order.web;

import com.vendora.order.dto.DtoOrder;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestOrderController {

    //  --- INDV ---
    RootEntity<RestPageableEntity<DtoOrder>> findMyOrders(UserDetails userDetails, RestPageableRequest request);

    RootEntity<DtoOrder> findOrderById(Long orderId, UserDetails userDetails);

    // --- CORP ---
    RootEntity<RestPageableEntity<DtoOrder>> findOrdersByStoreId(Long storeId, UserDetails userDetails, RestPageableRequest request);

    // --- ADM ---
    RootEntity<RestPageableEntity<DtoOrder>> findAllOrders(RestPageableRequest request);
}
