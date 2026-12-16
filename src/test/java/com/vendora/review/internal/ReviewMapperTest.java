package com.vendora.review.internal;

import com.vendora.catalog.domain.Product;
import com.vendora.review.domain.Review;
import com.vendora.account.domain.User;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReviewMapperTest {

    @Test
    void reviewer_name_is_masked_from_email() {
        User user = new User();
        user.setId(1L);
        user.setEmail("furkan.demirci@gmail.com");
        Product product = new Product();
        product.setId(2L);
        Review review = new Review();
        review.setUser(user);
        review.setProduct(product);

        assertEquals("F*** D***", new ReviewMapper().toDto(review).getReviewerName());
    }

    @Test
    void product_name_is_set_from_product() {
        User user = new User();
        user.setId(1L);
        user.setEmail("a@b.com");
        Product product = new Product();
        product.setId(2L);
        product.setName("Blue Mug");
        Review review = new Review();
        review.setUser(user);
        review.setProduct(product);

        assertEquals("Blue Mug", new ReviewMapper().toDto(review).getProductName());
    }

    @Test
    void reviewDtoHasNoUserId() throws Exception {
        User user = new User();
        user.setId(1L);
        user.setEmail("a@b.com");
        Product product = new Product();
        product.setId(2L);
        Review review = new Review();
        review.setUser(user);
        review.setProduct(product);

        JsonNode json = new ObjectMapper().findAndRegisterModules()
                .valueToTree(new ReviewMapper().toDto(review));

        assertFalse(json.has("userId"));
    }
}
