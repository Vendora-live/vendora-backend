package com.vendora.controllers;

import com.vendora.dto.request.DtoStoreReviewRequest;
import com.vendora.dto.response.DtoStoreReview;
import com.vendora.dto.response.DtoStoreScore;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestStoreReviewController {

    RootEntity<DtoStoreReview> createStoreReview(DtoStoreReviewRequest request, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoStoreReview>> getStoreReviews(Long storeId, RestPageableRequest request);

    RootEntity<DtoStoreScore> getStoreScore(Long storeId);

    RootEntity<RestPageableEntity<DtoStoreReview>> getMyStoreReviews(UserDetails userDetails, RestPageableRequest request);
}
