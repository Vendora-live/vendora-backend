package com.vendora.controllers;

import com.vendora.dto.request.DtoReviewRequest;
import com.vendora.dto.response.DtoReview;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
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
