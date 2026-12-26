package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.domain.Address;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.order.domain.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Default storage: images on disk, served by the backend under /uploads/. */
class ProductImageIntegrationTest extends BaseIntegrationTest {

    static final byte[] PICTURE = {(byte) 0xFF, (byte) 0xD8, 1, 2, 3};

    @TempDir
    static Path uploads;

    @DynamicPropertySource
    static void uploadDir(DynamicPropertyRegistry registry) {
        registry.add("app.upload.dir", () -> uploads.toString());
    }

    private User seller;
    private Product product;

    @BeforeEach
    void setUp() {
        seller = createActiveUser("seller-" + uid() + "@test.com", "Pass123!", RoleType.CORPORATE);
        product = createProduct(createStore(seller), new BigDecimal("10.00"));
    }

    @Test
    void an_uploaded_image_is_stored_shown_and_deleted() throws Exception {
        JsonNode image = upload();
        String url = image.get("imageUrl").asText();
        assertTrue(url.matches("/uploads/products/" + product.getId() + "/[0-9a-f-]{36}\\.jpg"), url);
        assertArrayEquals(PICTURE, Files.readAllBytes(file(url)));

        ResponseEntity<byte[]> shown = restTemplate.getForEntity(url, byte[].class);
        assertEquals(HttpStatus.OK, shown.getStatusCode());
        assertEquals(MediaType.IMAGE_JPEG, shown.getHeaders().getContentType());
        assertArrayEquals(PICTURE, shown.getBody());

        assertTrue(delete("/api/products/" + product.getId() + "/images/" + image.get("id").asLong())
                .getStatusCode().is2xxSuccessful());
        assertFalse(Files.exists(file(url)));
    }

    @Test
    void the_pictures_of_the_mails_are_open_to_everyone() {
        for (String path : new String[]{"/logo.png", "/instagram.png"}) {
            assertEquals(200, restTemplate.getForEntity(path, byte[].class).getStatusCode().value(), path);
        }
    }

    @Test
    void old_records_with_a_bare_file_name_are_served_from_the_uploads_root() throws Exception {
        Files.write(uploads.resolve("iPhone-15-Pro.jpg"), PICTURE);

        assertArrayEquals(PICTURE, restTemplate.getForObject("/uploads/iPhone-15-Pro.jpg", byte[].class));
    }

    @Test
    void deleting_a_product_deletes_its_files() {
        Path file = file(upload().get("imageUrl").asText());

        assertTrue(delete("/api/products/" + product.getId()).getStatusCode().is2xxSuccessful());

        assertFalse(Files.exists(file));
    }

    @Test
    void a_product_that_cannot_be_deleted_keeps_its_files() {
        Path file = file(upload().get("imageUrl").asText());
        User buyer = createActiveUser("buyer-" + uid() + "@test.com", "Pass123!", RoleType.INDIVIDUAL);
        Address address = createAddress(buyer);
        createOrderItem(createOrder(buyer, address, null, OrderStatus.PENDING), product, 1);

        assertTrue(delete("/api/products/" + product.getId()).getStatusCode().isError());

        assertTrue(productRepository.existsById(product.getId()));
        assertTrue(Files.exists(file), "the product is still there but its image is gone");
    }

    private Path file(String url) {
        return uploads.resolve(url.substring("/uploads/".length()));
    }

    private JsonNode upload() {
        HttpHeaders partHeaders = new HttpHeaders();
        partHeaders.setContentType(MediaType.IMAGE_JPEG);
        var part = new HttpEntity<>(new ByteArrayResource(PICTURE) {
            @Override
            public String getFilename() {
                return "photo.jpg";
            }
        }, partHeaders);
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("files", part);
        ResponseEntity<JsonNode> response = restTemplate.exchange("/api/products/" + product.getId() + "/images",
                HttpMethod.POST, new HttpEntity<>(form, bearerHeaders(tokenFor(seller))), JsonNode.class);
        assertTrue(response.getStatusCode().is2xxSuccessful(), String.valueOf(response));
        return response.getBody().get("payload").get(0);
    }

    private ResponseEntity<String> delete(String path) {
        return restTemplate.exchange(path, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(tokenFor(seller))), String.class);
    }
}
