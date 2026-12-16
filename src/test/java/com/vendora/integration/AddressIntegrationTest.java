package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.dto.DtoAddressRequest;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;

import static org.junit.jupiter.api.Assertions.*;

class AddressIntegrationTest extends BaseIntegrationTest {

    private DtoAddressRequest validRequest() {
        DtoAddressRequest r = new DtoAddressRequest();
        r.setCity("Istanbul");
        r.setDistrict("Kadikoy");
        r.setFullAddress("Moda Cad. 1");
        r.setPhoneNumber("5551234567");
        r.setZipCode("34710");
        return r;
    }

    private ResponseEntity<JsonNode> send(String url, HttpMethod method, DtoAddressRequest body, String token) {
        return restTemplate.exchange(url, method, new HttpEntity<>(body, bearerHeaders(token)), JsonNode.class);
    }

    private void assertBlankFieldErrors(ResponseEntity<JsonNode> response, String... fields) {
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        JsonNode errors = response.getBody().path("exception").path("message");
        for (String f : fields) {
            assertTrue(errors.path(f).isArray() && errors.path(f).size() > 0, "expected error for " + f);
        }
    }

    @Test
    void create_with_blank_fields_returns_400_with_field_errors() {
        String token = tokenFor(createActiveUser(uid() + "@test.com", "pass", RoleType.INDIVIDUAL));

        DtoAddressRequest r = new DtoAddressRequest();
        r.setCity("");
        r.setDistrict("   ");
        r.setFullAddress(null);
        r.setPhoneNumber("");

        assertBlankFieldErrors(send("/api/addresses", HttpMethod.POST, r, token),
                "city", "district", "fullAddress", "phoneNumber", "zipCode");
    }

    @Test
    void create_valid_returns_200_and_appears_in_my_addresses() {
        User user = createActiveUser(uid() + "@test.com", "pass", RoleType.INDIVIDUAL);
        String token = tokenFor(user);

        ResponseEntity<JsonNode> created = send("/api/addresses", HttpMethod.POST, validRequest(), token);
        assertEquals(HttpStatus.OK, created.getStatusCode());
        long id = created.getBody().path("payload").path("id").asLong();

        ResponseEntity<JsonNode> list = restTemplate.exchange(
                "/api/addresses/my-addresses?pageNumber=0&pageSize=100",
                HttpMethod.GET, new HttpEntity<>(bearerHeaders(token)), JsonNode.class);
        assertEquals(HttpStatus.OK, list.getStatusCode());
        JsonNode content = list.getBody().path("payload").path("content");
        assertEquals(1, content.size());
        assertEquals(id, content.get(0).path("id").asLong());
        assertEquals("Istanbul", content.get(0).path("city").asText());
    }

    @Test
    void update_with_blank_field_returns_400() {
        String token = tokenFor(createActiveUser(uid() + "@test.com", "pass", RoleType.INDIVIDUAL));
        long id = send("/api/addresses", HttpMethod.POST, validRequest(), token)
                .getBody().path("payload").path("id").asLong();

        DtoAddressRequest r = validRequest();
        r.setCity(" ");

        assertBlankFieldErrors(send("/api/addresses/" + id, HttpMethod.PUT, r, token), "city");
    }
}
