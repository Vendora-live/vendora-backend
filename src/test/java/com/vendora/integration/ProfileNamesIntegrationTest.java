package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.dto.DtoCustomerProfileRequest;
import com.vendora.account.domain.CustomerProfile;
import com.vendora.account.domain.User;
import com.vendora.account.domain.MembershipType;
import com.vendora.account.domain.RoleType;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;

import static org.junit.jupiter.api.Assertions.*;

class ProfileNamesIntegrationTest extends BaseIntegrationTest {

    @org.springframework.beans.factory.annotation.Autowired
    private com.vendora.account.internal.CustomerProfileRepository profileRepository;

    private ResponseEntity<JsonNode> get(String token) {
        return restTemplate.exchange("/api/customer-profiles/my-profile", HttpMethod.GET,
                new HttpEntity<>(bearerHeaders(token)), JsonNode.class);
    }

    private ResponseEntity<JsonNode> update(String token, DtoCustomerProfileRequest body) {
        return restTemplate.exchange("/api/customer-profiles/my-profile/update", HttpMethod.PUT,
                new HttpEntity<>(body, bearerHeaders(token)), JsonNode.class);
    }

    private User userWithProfile(String first, String last) {
        User user = createActiveUser(uid() + "@test.com", "pass", RoleType.INDIVIDUAL);
        user.setFirstName(first);
        user.setLastName(last);
        user = userRepository.save(user);
        CustomerProfile profile = new CustomerProfile();
        profile.setUser(user);
        profile.setMembershipType(MembershipType.STANDARD);
        profileRepository.save(profile);
        return user;
    }

    @Test
    void profile_response_contains_first_and_last_name() {
        User user = userWithProfile("Furkan", "Demirci");

        ResponseEntity<JsonNode> response = get(tokenFor(user));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        JsonNode payload = response.getBody().path("payload");
        assertEquals("Furkan", payload.path("firstName").asText());
        assertEquals("Demirci", payload.path("lastName").asText());
    }

    @Test
    void profile_response_contains_the_membership_type() {
        User user = userWithProfile("Furkan", "Demirci");
        CustomerProfile profile = profileRepository.findByUserId(user.getId()).orElseThrow();
        profile.setMembershipType(MembershipType.VIP);
        profileRepository.save(profile);

        assertEquals("VIP", get(tokenFor(user)).getBody().at("/payload/membershipType").asText());
    }

    @Test
    void profile_update_changes_names_trimmed() {
        User user = userWithProfile("Old", "Name");
        DtoCustomerProfileRequest req = new DtoCustomerProfileRequest();
        req.setCity("Izmir");
        req.setFirstName("  Furkan ");
        req.setLastName(" Demirci  ");

        ResponseEntity<JsonNode> response = update(tokenFor(user), req);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("Furkan", response.getBody().path("payload").path("firstName").asText());
        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertEquals("Furkan", reloaded.getFirstName());
        assertEquals("Demirci", reloaded.getLastName());
    }

    @Test
    void profile_update_without_names_keeps_existing_names() {
        User user = userWithProfile("Furkan", "Demirci");
        DtoCustomerProfileRequest req = new DtoCustomerProfileRequest();
        req.setCity("Izmir");

        update(tokenFor(user), req);

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertEquals("Furkan", reloaded.getFirstName());
    }

    @Test
    void profile_update_blank_name_clears_it() {
        User user = userWithProfile("Furkan", "Demirci");
        DtoCustomerProfileRequest req = new DtoCustomerProfileRequest();
        req.setFirstName("   ");
        req.setLastName("Demirci");

        update(tokenFor(user), req);

        assertNull(userRepository.findById(user.getId()).orElseThrow().getFirstName());
    }

    @Test
    void profile_update_rejects_name_over_50_chars() {
        User user = userWithProfile("Furkan", "Demirci");
        DtoCustomerProfileRequest req = new DtoCustomerProfileRequest();
        req.setFirstName("x".repeat(51));

        assertEquals(HttpStatus.BAD_REQUEST, update(tokenFor(user), req).getStatusCode());
    }
}
