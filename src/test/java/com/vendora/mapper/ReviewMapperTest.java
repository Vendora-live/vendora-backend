package com.vendora.mapper;

import com.vendora.entities.Product;
import com.vendora.entities.Review;
import com.vendora.entities.User;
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
}
