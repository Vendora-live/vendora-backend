package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.account.domain.Address;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.store.domain.Store;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipmentRecreateIntegrationTest extends BaseIntegrationTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private JsonNode call(HttpMethod method, String url, String token, String body) {
        HttpHeaders headers = bearerHeaders(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> response = restTemplate.exchange(url, method, new HttpEntity<>(body, headers), String.class);
        assertTrue(response.getStatusCode().is2xxSuccessful(), method + " " + url + " -> " + response.getStatusCode() + " " + response.getBody());
        try {
            return mapper.readTree(response.getBody()).get("payload");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void shipmentCanBeRecreatedAfterCancelAndThenDelivered() {
        User seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);
        User admin = createActiveUser(uid() + "@admin.com", "pass", RoleType.ADMIN);
        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        Address address = createAddress(buyer);
        Order master = createOrder(buyer, address, null, OrderStatus.PAID);
        Order sub = createOrder(buyer, address, master, OrderStatus.PAID);
        sub.setStore(store);
        sub = orderRepository.save(sub);

        String sellerToken = tokenFor(seller);
        String adminToken = tokenFor(admin);
        String init = "{\"childOrderId\":" + sub.getId() + ",\"warehouse\":\"W1\",\"mode\":\"STANDARD\"}";

        long first = call(HttpMethod.POST, "/api/shipments/initialize", sellerToken, init).get("id").asLong();
        call(HttpMethod.PUT, "/api/shipments/" + first + "/status?newStatus=PENDING", adminToken, null);
        call(HttpMethod.PUT, "/api/shipments/" + first + "/cancel", adminToken, null);
        assertEquals(OrderStatus.PAID, orderRepository.findById(sub.getId()).orElseThrow().getStatus());

        long second = call(HttpMethod.POST, "/api/shipments/initialize", sellerToken, init).get("id").asLong();
        call(HttpMethod.PUT, "/api/shipments/" + second + "/status?newStatus=DELIVERED", adminToken, null);

        Order reloadedSub = orderRepository.findById(sub.getId()).orElseThrow();
        assertEquals(OrderStatus.DELIVERED, reloadedSub.getStatus());
        assertNotNull(reloadedSub.getDeliveredAt());
        assertEquals(OrderStatus.DELIVERED, orderRepository.findById(master.getId()).orElseThrow().getStatus());

        JsonNode byOrder = call(HttpMethod.GET, "/api/shipments/order/" + sub.getId(), sellerToken, null);
        assertEquals(second, byOrder.get("id").asLong());
    }
}
