package com.vendora.integration;

import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Characterization: the audit_logs rows written by the admin user endpoints. */
class AdminAuditIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private List<Map<String, Object>> auditRows(Long adminId) {
        return jdbc.queryForList("select user_role, action, details from audit_logs where user_id = ? order by id", adminId);
    }

    @Test
    void updating_a_user_writes_one_user_updated_row() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User target = createActiveUser(uid() + "@target.com", "pass1234", RoleType.INDIVIDUAL);
        String newEmail = uid() + "@renamed.com";
        HttpHeaders headers = bearerHeaders(tokenFor(admin));
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"email\":\"" + newEmail + "\",\"password\":\"secret123\",\"roleType\":\"INDIVIDUAL\"}";

        ResponseEntity<String> response = restTemplate.exchange("/api/users/" + target.getId(), HttpMethod.PUT,
                new HttpEntity<>(body, headers), String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        List<Map<String, Object>> rows = auditRows(admin.getId());
        assertEquals(1, rows.size());
        assertEquals("ADMIN", rows.get(0).get("user_role"));
        assertEquals("USER_UPDATED", rows.get(0).get("action"));
        assertEquals("Updated user id=" + target.getId() + " email=" + newEmail, rows.get(0).get("details"));
    }

    @Test
    void deleting_a_user_writes_one_user_deleted_row() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User target = createActiveUser(uid() + "@target.com", "pass1234", RoleType.INDIVIDUAL);

        ResponseEntity<String> response = restTemplate.exchange("/api/users/" + target.getId(), HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(tokenFor(admin))), String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        List<Map<String, Object>> rows = auditRows(admin.getId());
        assertEquals(1, rows.size());
        assertEquals("ADMIN", rows.get(0).get("user_role"));
        assertEquals("USER_DELETED", rows.get(0).get("action"));
        assertEquals("Deleted user id=" + target.getId() + " email=" + target.getEmail(), rows.get(0).get("details"));
    }

    @Test
    void a_failed_deletion_rolls_the_audit_row_back_with_everything_else() {
        User admin = createActiveUser(uid() + "@admin.com", "pass1234", RoleType.ADMIN);
        User seller = createActiveUser(uid() + "@seller.com", "pass1234", RoleType.CORPORATE);
        createProduct(createStore(seller), new java.math.BigDecimal("10.00"));

        ResponseEntity<String> response = restTemplate.exchange("/api/users/" + seller.getId(), HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(tokenFor(admin))), String.class);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(0, auditRows(admin.getId()).size());
    }
}
