package com.vendora.mapper;

import com.vendora.dto.response.DtoStoreReview;
import com.vendora.entities.Store;
import com.vendora.entities.StoreReview;
import com.vendora.entities.User;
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
    void masks_local_part_keeping_first_character_and_domain() {
        assertEquals("f***@gmail.com", mapWithEmail("furkan@gmail.com").getUserEmail());
    }

    @Test
    void one_character_local_part_is_masked_without_leaking() {
        assertEquals("a***@x.com", mapWithEmail("a@x.com").getUserEmail());
    }

    @Test
    void null_email_gives_null() {
        assertNull(mapWithEmail(null).getUserEmail());
    }

    @Test
    void invalid_email_without_at_sign_is_fully_masked() {
        assertEquals("***", mapWithEmail("not-an-email").getUserEmail());
        assertEquals("***", mapWithEmail("@gmail.com").getUserEmail());
    }
}
