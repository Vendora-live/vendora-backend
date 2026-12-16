package com.vendora.integration;

import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import com.vendora.account.internal.RecoveryCodeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RecoveryCodeServiceIntegrationTest extends BaseIntegrationTest {

    private static final String FORMAT = "^[abcdefghjkmnpqrstuvwxyz23456789]{4}-[abcdefghjkmnpqrstuvwxyz23456789]{4}$";

    @Autowired
    private RecoveryCodeService service;
    @Autowired
    private JdbcTemplate jdbc;

    private User user() {
        return createActiveUser(uid() + "@test.com", "pass12345", RoleType.INDIVIDUAL);
    }

    @Test
    void regenerate_returns_ten_distinct_codes_in_format_and_stores_only_bcrypt_hashes() {
        User u = user();

        List<String> codes = service.regenerate(u);

        assertEquals(10, codes.size());
        assertEquals(10, new HashSet<>(codes).size());
        codes.forEach(c -> assertTrue(c.matches(FORMAT), c));
        List<String> hashes = jdbc.queryForList(
                "SELECT code_hash FROM recovery_codes WHERE user_id = ?", String.class, u.getId());
        assertEquals(10, hashes.size());
        hashes.forEach(h -> {
            assertTrue(h.startsWith("$2"), "not BCrypt");
            assertFalse(codes.contains(h));
        });
    }

    @Test
    void consume_is_true_once_then_false_and_remaining_drops() {
        User u = user();
        String code = service.regenerate(u).get(0);

        assertEquals(10, service.remaining(u));
        assertTrue(service.consume(u, code));
        assertFalse(service.consume(u, code));
        assertEquals(9, service.remaining(u));
    }

    @Test
    void consume_normalises_case_spaces_and_missing_dash() {
        User u = user();
        List<String> codes = service.regenerate(u);
        String a = codes.get(0), b = codes.get(1), c = codes.get(2);

        assertTrue(service.consume(u, " " + a.toUpperCase() + " "));
        assertTrue(service.consume(u, b.replace("-", "")));
        assertTrue(service.consume(u, c.substring(0, 4) + " " + c.substring(5)));
        assertFalse(service.consume(u, "zzzz-zzzz"));
        assertFalse(service.consume(u, null));
    }

    @Test
    void regenerate_replaces_old_codes() {
        User u = user();
        String old = service.regenerate(u).get(0);

        service.regenerate(u);

        assertFalse(service.consume(u, old));
        assertEquals(10, service.remaining(u));
    }

    @Test
    void codes_of_one_user_do_not_work_for_another() {
        User u = user();
        User other = user();
        String code = service.regenerate(u).get(0);
        service.regenerate(other);

        assertFalse(service.consume(other, code));
    }

    @Test
    void deleteAll_removes_every_code() {
        User u = user();
        service.regenerate(u);

        service.deleteAll(u);

        assertEquals(0, service.remaining(u));
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM recovery_codes WHERE user_id = ?", Integer.class, u.getId()));
    }
}
