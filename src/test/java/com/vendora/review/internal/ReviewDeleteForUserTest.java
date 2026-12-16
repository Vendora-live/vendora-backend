package com.vendora.review.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ReviewDeleteForUserTest {

    @Mock ReviewRepository reviewRepository;

    @InjectMocks ReviewServiceImpl reviewService;

    @Test
    void removes_the_reviews_written_by_the_user() {
        reviewService.deleteForUser(9L);

        verify(reviewRepository).deleteAllByUserId(9L);
    }
}
