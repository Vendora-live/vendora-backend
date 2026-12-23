package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.junit.jupiter.api.Assertions.*;

/** app.storage.type=s3 against WireMock. The real bucket and CloudFront are Terraform's (Phase 6). */
@DirtiesContext
class ProductImageS3IntegrationTest extends BaseIntegrationTest {

    private static final byte[] PICTURE = "picture-bytes".getBytes();
    private static final WireMockServer S3 = new WireMockServer(options().dynamicPort());
    /** What the container gets from AWS_REGION and the machine's IAM role, plus our fake endpoint. */
    private static final Map<String, String> AWS = Map.of("aws.region", "eu-central-1",
            "aws.accessKeyId", "test", "aws.secretAccessKey", "test");

    @DynamicPropertySource
    static void s3(DynamicPropertyRegistry registry) {
        S3.start();
        AWS.forEach(System::setProperty);
        System.setProperty("aws.endpointUrlS3", "http://127.0.0.1:" + S3.port());
        registry.add("app.storage.type", () -> "s3");
        registry.add("app.storage.s3-bucket", () -> "vendora-images");
        registry.add("app.storage.public-base-url", () -> "https://img.vendora.test/");
    }

    @AfterAll
    static void stop() {
        AWS.keySet().forEach(System::clearProperty);
        System.clearProperty("aws.endpointUrlS3");
        S3.stop();
    }

    private User seller;
    private Product product;

    @BeforeEach
    void setUp() {
        S3.resetAll();
        S3.stubFor(any(anyUrl()).willReturn(ok()));
        seller = createActiveUser("seller-" + uid() + "@test.com", "Pass123!", RoleType.CORPORATE);
        product = createProduct(createStore(seller), new BigDecimal("10.00"));
    }

    @Test
    void an_uploaded_image_goes_to_the_bucket_and_is_deleted_from_it() {
        ResponseEntity<JsonNode> uploaded = upload();

        JsonNode image = uploaded.getBody().get("payload").get(0);
        String url = image.get("imageUrl").asText();
        assertTrue(url.matches("/uploads/products/" + product.getId() + "/[0-9a-f-]{36}\\.jpg"), url);
        S3.verify(1, putRequestedFor(urlPathEqualTo("/vendora-images" + url))
                .withHeader("Content-Type", equalTo("image/jpeg"))
                .withHeader("Cache-Control", equalTo("public, max-age=31536000, immutable"))
                .withRequestBody(containing("picture-bytes")));

        restTemplate.exchange("/api/products/" + product.getId() + "/images/" + image.get("id").asLong(),
                HttpMethod.DELETE, new HttpEntity<>(bearerHeaders(tokenFor(seller))), String.class);

        S3.verify(1, deleteRequestedFor(urlPathEqualTo("/vendora-images" + url)));
    }

    @Test
    void a_failed_upload_leaves_no_image_record() {
        S3.stubFor(put(anyUrl()).willReturn(forbidden()));

        ResponseEntity<JsonNode> response = upload();

        assertTrue(response.getStatusCode().isError());
        assertTrue(response.getBody().toString().contains("IMAGE_STORE_FAILED"), String.valueOf(response.getBody()));
        assertEquals(0L, em.createQuery("select count(i) from ProductImage i where i.product.id = :id")
                .setParameter("id", product.getId()).getSingleResult());
    }

    @Test
    void image_addresses_redirect_to_the_cdn_for_new_and_old_records() throws IOException {
        for (String path : new String[]{"/uploads/products/5/a.jpg", "/uploads/iPhone-15-Pro.webp", "/uploads/a%20b.jpg"}) {
            HttpURLConnection connection = (HttpURLConnection) URI.create(restTemplate.getRootUri() + path).toURL().openConnection();
            connection.setInstanceFollowRedirects(false);

            assertEquals(302, connection.getResponseCode(), path);
            assertEquals("https://img.vendora.test" + path, connection.getHeaderField("Location"));
            assertEquals("max-age=86400, public", connection.getHeaderField("Cache-Control"));
        }
    }

    private ResponseEntity<JsonNode> upload() {
        HttpHeaders partHeaders = new HttpHeaders();
        partHeaders.setContentType(MediaType.IMAGE_JPEG);
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("files", new HttpEntity<>(new ByteArrayResource(PICTURE) {
            @Override
            public String getFilename() {
                return "photo.jpg";
            }
        }, partHeaders));
        return restTemplate.exchange("/api/products/" + product.getId() + "/images", HttpMethod.POST,
                new HttpEntity<>(form, bearerHeaders(tokenFor(seller))), JsonNode.class);
    }
}
