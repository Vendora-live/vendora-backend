package com.vendora.services;

import com.vendora.dto.request.DtoStoreReviewRequest;
import com.vendora.dto.response.DtoStoreReview;
import com.vendora.dto.response.DtoStoreScore;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface IStoreReviewService {

    DtoStoreReview createStoreReview(DtoStoreReviewRequest request, Long userId);

    RestPageableEntity<DtoStoreReview> getStoreReviews(Long storeId, RestPageableRequest request);

    DtoStoreScore getStoreScore(Long storeId);

    RestPageableEntity<DtoStoreReview> getMyStoreReviews(Long userId, RestPageableRequest request);
}
