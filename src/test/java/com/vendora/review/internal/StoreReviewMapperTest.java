package com.vendora.review.internal;

import com.vendora.review.dto.DtoStoreReview;
import com.vendora.store.domain.Store;
import com.vendora.review.domain.StoreReview;
import com.vendora.account.domain.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StoreReviewMapperTest {

    private final StoreReviewMapper mapper = new StoreReviewMapper();

    private DtoStoreReview mapWithEmail(String email) {
        User user = new User();
        user.setId(1L);
        user.setEmail(email);
        Store store = new Store();
        store.setId(2L);
        StoreReview review = new StoreReview();
        review.setUser(user);
        review.setStore(store);
        review.setDeliveryRating(5);
        review.setCommunicationRating(4);
        review.setPackagingRating(3);
        return mapper.toDto(review);
    }

    @Test
    void reviewer_name_is_masked_like_product_reviews() {
        assertEquals("F*** D***", mapWithEmail("furkan.demirci@gmail.com").getReviewerName());
    }

    @Test
    void invalid_email_gives_fully_masked_name() {
        assertEquals("***", mapWithEmail(null).getReviewerName());
    }

    @Test
    void json_has_no_user_id() {
        com.fasterxml.jackson.databind.JsonNode json = new com.fasterxml.jackson.databind.ObjectMapper()
                .findAndRegisterModules().valueToTree(mapWithEmail("a@b.com"));
        assertFalse(json.has("userId"));
    }
}
