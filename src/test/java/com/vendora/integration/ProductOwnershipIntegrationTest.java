package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ProductOwnershipIntegrationTest extends BaseIntegrationTest {

    private ResponseEntity<JsonNode> postProduct(User caller, Long storeId, String sku) {
        Map<String, Object> body = Map.of(
                "name", "Owned Product", "sku", sku, "unitPrice", 10,
                "stockQuantity", 5, "storeId", storeId);
        return restTemplate.exchange("/api/products", HttpMethod.POST,
                new HttpEntity<>(body, bearerHeaders(tokenFor(caller))), JsonNode.class);
    }

    @Test
    void sellerCannotCreateProductInAnotherStore() {
        User sellerA = createActiveUser(uid() + "@a.com", "pass", RoleType.CORPORATE);
        Store storeA = createStore(sellerA);
        User sellerB = createActiveUser(uid() + "@b.com", "pass", RoleType.CORPORATE);
        createStore(sellerB);
        String sku = "OWN-" + uid();

        ResponseEntity<JsonNode> response = postProduct(sellerB, storeA.getId(), sku);

        assertFalse(response.getStatusCode().is2xxSuccessful(), "status " + response.getStatusCode());
        assertFalse(productRepository.existsBySku(sku));
    }

    @Test
    void sellerCanCreateProductInOwnStore() {
        User seller = createActiveUser(uid() + "@a.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);
        String sku = "OWN-" + uid();

        ResponseEntity<JsonNode> response = postProduct(seller, store.getId(), sku);

        assertTrue(response.getStatusCode().is2xxSuccessful(), "status " + response.getStatusCode());
        assertTrue(productRepository.existsBySku(sku));
    }
}
