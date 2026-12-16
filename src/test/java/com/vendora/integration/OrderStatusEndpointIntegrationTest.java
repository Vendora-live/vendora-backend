package com.vendora.integration;

import com.vendora.account.domain.Address;
import com.vendora.order.domain.Order;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.User;
import com.vendora.order.domain.OrderStatus;
import com.vendora.account.domain.RoleType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class OrderStatusEndpointIntegrationTest extends BaseIntegrationTest {

    @Test
    void sellerCannotChangeOrderStatusDirectly() {
        User sellerA = createActiveUser(uid() + "@a.com", "pass", RoleType.CORPORATE);
        Store storeA = createStore(sellerA);
        User sellerB = createActiveUser(uid() + "@b.com", "pass", RoleType.CORPORATE);
        createStore(sellerB);

        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        Address address = createAddress(buyer);
        Order master = createOrder(buyer, address, null, OrderStatus.PAID);
        Order sub = createOrder(buyer, address, master, OrderStatus.PAID);
        sub.setStore(storeA);
        sub = orderRepository.save(sub);

        // The hole: seller B sends seller A's real storeId, the old endpoint trusted it.
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/orders/sub-order/" + sub.getId() + "/status?status=DELIVERED&storeId=" + storeA.getId(),
                HttpMethod.PATCH, new HttpEntity<>(bearerHeaders(tokenFor(sellerB))), String.class);

        assertFalse(response.getStatusCode().is2xxSuccessful(), "status " + response.getStatusCode());
        assertEquals(OrderStatus.PAID, orderRepository.findById(sub.getId()).orElseThrow().getStatus());
        assertEquals(OrderStatus.PAID, orderRepository.findById(master.getId()).orElseThrow().getStatus());
    }
}
