package com.vendora.integration;

import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.cart.ICartService;
import com.vendora.store.domain.CorporateUpdateRequest;
import com.vendora.store.domain.CorporateUpdateRequestStatus;
import com.vendora.store.internal.CorporateUpdateRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;

/** A failure after the cart was deleted rolls the whole approval back, the cart included. */
class CorporateApprovalRollbackIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private CorporateUpdateRequestRepository requests;
    @SpyBean
    private ICartService cartService;

    @Test
    void failure_during_approval_rolls_everything_back() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User applicant = createActiveUser(uid() + "@applicant.com", "pass1234", RoleType.INDIVIDUAL);
        CorporateUpdateRequest request = new CorporateUpdateRequest();
        request.setUser(applicant);
        request.setCompanyName("Acme " + uid());
        request.setReason("We sell things");
        request.setStatus(CorporateUpdateRequestStatus.PENDING);
        request = requests.save(request);
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("boom after the cart was deleted");
        }).when(cartService).deleteForUser(anyLong());

        HttpHeaders headers = bearerHeaders(tokenFor(admin));
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/corporate-applications/" + request.getId() + "/review", HttpMethod.PUT,
                new HttpEntity<>("{\"status\":\"APPROVED\",\"adminNote\":\"note\"}", headers), String.class);

        assertTrue(response.getStatusCode().is5xxServerError());
        assertEquals("INDIVIDUAL", jdbc.queryForObject("select role_type from users where id = ?", String.class, applicant.getId()));
        assertEquals(0, jdbc.queryForObject("select count(*) from stores where owner_id = ?", Integer.class, applicant.getId()));
        assertEquals("PENDING", jdbc.queryForObject("select status from corporate_update_requests where id = ?",
                String.class, request.getId()));
        assertEquals(1, jdbc.queryForObject("select count(*) from carts where user_id = ?", Integer.class, applicant.getId()));
        assertEquals(0, jdbc.queryForObject("select count(*) from audit_logs where user_id = ?", Integer.class, admin.getId()));
    }
}
