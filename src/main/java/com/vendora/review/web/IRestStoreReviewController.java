package com.vendora.review.web;

import com.vendora.review.dto.DtoStoreReviewRequest;
import com.vendora.review.dto.DtoStoreReview;
import com.vendora.review.dto.DtoStoreScore;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestStoreReviewController {

    RootEntity<DtoStoreReview> createStoreReview(DtoStoreReviewRequest request, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoStoreReview>> getStoreReviews(Long storeId, RestPageableRequest request);

    RootEntity<DtoStoreScore> getStoreScore(Long storeId);

    RootEntity<RestPageableEntity<DtoStoreReview>> getMyStoreReviews(UserDetails userDetails, RestPageableRequest request);
}
