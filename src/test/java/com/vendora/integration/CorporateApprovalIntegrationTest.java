package com.vendora.integration;

import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.cart.dto.DtoCartItemRequest;
import com.vendora.store.domain.CorporateUpdateRequest;
import com.vendora.store.domain.CorporateUpdateRequestStatus;
import com.vendora.store.internal.CorporateUpdateRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * PUT /api/corporate-applications/{id}/review. Approving an application really deletes the applicant's cart
 * (row, items and cached copy); rejecting keeps it.
 */
class CorporateApprovalIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private CorporateUpdateRequestRepository requests;
    @Autowired
    private StringRedisTemplate redis;

    private CorporateUpdateRequest pendingRequest(User applicant) {
        CorporateUpdateRequest r = new CorporateUpdateRequest();
        r.setUser(applicant);
        r.setCompanyName("Acme " + uid());
        r.setReason("We sell things");
        r.setStatus(CorporateUpdateRequestStatus.PENDING);
        return requests.save(r);
    }

    private ResponseEntity<String> review(User admin, CorporateUpdateRequest request, String status) {
        HttpHeaders headers = bearerHeaders(tokenFor(admin));
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange("/api/corporate-applications/" + request.getId() + "/review", HttpMethod.PUT,
                new HttpEntity<>("{\"status\":\"" + status + "\",\"adminNote\":\"note\"}", headers), String.class);
    }

    private int count(String table, String column, Long id) {
        return jdbc.queryForObject("select count(*) from " + table + " where " + column + " = ?", Integer.class, id);
    }

    @Test
    void approval_makes_the_applicant_corporate_creates_the_store_and_logs_the_review() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User applicant = createActiveUser(uid() + "@applicant.com", "pass1234", RoleType.INDIVIDUAL);
        CorporateUpdateRequest request = pendingRequest(applicant);

        ResponseEntity<String> response = review(admin, request, "APPROVED");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("CORPORATE", jdbc.queryForObject("select role_type from users where id = ?", String.class, applicant.getId()));
        List<Map<String, Object>> stores = jdbc.queryForList("select name, status from stores where owner_id = ?", applicant.getId());
        assertEquals(1, stores.size());
        assertEquals(request.getCompanyName(), stores.get(0).get("name"));
        assertEquals("ACTIVE", stores.get(0).get("status"));
        assertEquals("APPROVED", jdbc.queryForObject("select status from corporate_update_requests where id = ?",
                String.class, request.getId()));
        assertEquals(0, count("carts", "user_id", applicant.getId()));

        List<Map<String, Object>> audit = jdbc.queryForList(
                "select user_role, action, details from audit_logs where user_id = ?", admin.getId());
        assertEquals(1, audit.size());
        assertEquals("ADMIN", audit.get(0).get("user_role"));
        assertEquals("CORPORATE_REQUEST_REVIEWED", audit.get(0).get("action"));
        assertEquals("Request id=" + request.getId() + " → APPROVED | applicant=" + applicant.getEmail(),
                audit.get(0).get("details"));
    }

    @Test
    void rejection_keeps_role_and_cart_creates_no_store_and_still_logs_the_review() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User applicant = createActiveUser(uid() + "@applicant.com", "pass1234", RoleType.INDIVIDUAL);
        CorporateUpdateRequest request = pendingRequest(applicant);

        ResponseEntity<String> response = review(admin, request, "REJECTED");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("INDIVIDUAL", jdbc.queryForObject("select role_type from users where id = ?", String.class, applicant.getId()));
        assertEquals(0, count("stores", "owner_id", applicant.getId()));
        assertEquals(1, count("carts", "user_id", applicant.getId()));
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_logs where user_id = ? "
                + "and action = 'CORPORATE_REQUEST_REVIEWED'", Integer.class, admin.getId()));
    }

    @Test
    void approval_deletes_the_cart_together_with_its_items() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User applicant = createActiveUser(uid() + "@applicant.com", "pass1234", RoleType.INDIVIDUAL);
        User seller = createActiveUser(uid() + "@seller.com", "pass1234", RoleType.CORPORATE);
        DtoCartItemRequest item = new DtoCartItemRequest();
        item.setProductId(createProduct(createStore(seller), new BigDecimal("10.00")).getId());
        item.setQuantity(2);
        assertEquals(HttpStatus.OK, restTemplate.exchange("/api/carts/add-item", HttpMethod.POST,
                new HttpEntity<>(item, bearerHeaders(tokenFor(applicant))), String.class).getStatusCode());
        CorporateUpdateRequest request = pendingRequest(applicant);

        assertEquals(HttpStatus.OK, review(admin, request, "APPROVED").getStatusCode());

        assertEquals(0, count("carts", "user_id", applicant.getId()));
        assertEquals(0, jdbc.queryForObject("select count(*) from cart_items ci join carts c on c.id = ci.cart_id "
                + "where c.user_id = ?", Integer.class, applicant.getId()));
        assertEquals(0, jdbc.queryForObject("select count(*) from cart_items where product_id = ?",
                Integer.class, item.getProductId()));
    }

    @Test
    void approval_drops_the_cached_cart() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User applicant = createActiveUser(uid() + "@applicant.com", "pass1234", RoleType.INDIVIDUAL);
        String key = "cart:user:" + applicant.getId();
        assertEquals(HttpStatus.OK, restTemplate.exchange("/api/carts/my-cart", HttpMethod.GET,
                new HttpEntity<>(bearerHeaders(tokenFor(applicant))), String.class).getStatusCode());
        assertNotNull(redis.opsForValue().get(key), "cart cache should be filled before the approval");

        assertEquals(HttpStatus.OK, review(admin, pendingRequest(applicant), "APPROVED").getStatusCode());

        assertNull(redis.opsForValue().get(key));
    }

    @Test
    void applicant_without_a_cart_can_still_be_approved() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User applicant = createActiveUser(uid() + "@applicant.com", "pass1234", RoleType.INDIVIDUAL);
        jdbc.update("delete from carts where user_id = ?", applicant.getId());

        ResponseEntity<String> response = review(admin, pendingRequest(applicant), "APPROVED");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("CORPORATE", jdbc.queryForObject("select role_type from users where id = ?", String.class, applicant.getId()));
        assertEquals(1, count("stores", "owner_id", applicant.getId()));
    }

    @Test
    void rejection_keeps_the_cart_with_its_items_and_the_cache() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User applicant = createActiveUser(uid() + "@applicant.com", "pass1234", RoleType.INDIVIDUAL);
        User seller = createActiveUser(uid() + "@seller.com", "pass1234", RoleType.CORPORATE);
        DtoCartItemRequest item = new DtoCartItemRequest();
        item.setProductId(createProduct(createStore(seller), new BigDecimal("10.00")).getId());
        item.setQuantity(1);
        assertEquals(HttpStatus.OK, restTemplate.exchange("/api/carts/add-item", HttpMethod.POST,
                new HttpEntity<>(item, bearerHeaders(tokenFor(applicant))), String.class).getStatusCode());

        assertEquals(HttpStatus.OK, review(admin, pendingRequest(applicant), "REJECTED").getStatusCode());

        assertEquals(1, count("carts", "user_id", applicant.getId()));
        assertEquals(1, jdbc.queryForObject("select count(*) from cart_items ci join carts c on c.id = ci.cart_id "
                + "where c.user_id = ?", Integer.class, applicant.getId()));
        assertNotNull(redis.opsForValue().get("cart:user:" + applicant.getId()));
    }

    @Test
    void approved_seller_has_no_cart_and_the_cart_endpoints_answer_user_not_found() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User applicant = createActiveUser(uid() + "@applicant.com", "pass1234", RoleType.INDIVIDUAL);
        assertEquals(HttpStatus.OK, review(admin, pendingRequest(applicant), "APPROVED").getStatusCode());
        User seller = userRepository.findById(applicant.getId()).orElseThrow();
        String token = tokenFor(seller);

        ResponseEntity<String> myCart = restTemplate.exchange("/api/carts/my-cart", HttpMethod.GET,
                new HttpEntity<>(bearerHeaders(token)), String.class);
        DtoCartItemRequest item = new DtoCartItemRequest();
        item.setProductId(createProduct(createStore(createActiveUser(uid() + "@s.com", "pass1234", RoleType.CORPORATE)),
                new BigDecimal("10.00")).getId());
        item.setQuantity(1);
        ResponseEntity<String> addItem = restTemplate.exchange("/api/carts/add-item", HttpMethod.POST,
                new HttpEntity<>(item, bearerHeaders(token)), String.class);

        assertEquals(HttpStatus.BAD_REQUEST, myCart.getStatusCode());
        assertEquals(true, myCart.getBody().contains("\"errorKey\":\"USER_NOT_FOUND\""));
        assertEquals(HttpStatus.BAD_REQUEST, addItem.getStatusCode());
        assertEquals(true, addItem.getBody().contains("\"errorKey\":\"USER_NOT_FOUND\""));
    }
}
