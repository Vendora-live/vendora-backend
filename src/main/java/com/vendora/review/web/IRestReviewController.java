package com.vendora.review.web;

import com.vendora.review.dto.DtoReviewRequest;
import com.vendora.review.dto.DtoReview;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestReviewController {

    RootEntity<DtoReview> createReview(DtoReviewRequest request, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoReview>> getProductReviews(Long productId, RestPageableRequest request);

    RootEntity<RestPageableEntity<DtoReview>> findAllReviews(RestPageableRequest request);

    RootEntity<DtoReview> findReviewById(Long id);

    RootEntity<RestPageableEntity<DtoReview>> findReviewsByUser(Long userId, UserDetails userDetails, RestPageableRequest request);

    RootEntity<RestPageableEntity<DtoReview>> findMyReviews(UserDetails userDetails, RestPageableRequest request);

    RootEntity<RestPageableEntity<DtoReview>> findReviewsByStoreId(Long storeId, UserDetails userDetails, RestPageableRequest request);

    RootEntity<DtoReview> updateReview(Long reviewId, DtoReviewRequest request, UserDetails userDetails);

    RootEntity<Void> deleteMyReview(Long reviewId, UserDetails userDetails);

    RootEntity<Void> deleteReview(Long reviewId);
}
