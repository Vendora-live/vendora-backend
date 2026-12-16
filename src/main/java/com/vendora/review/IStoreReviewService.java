package com.vendora.review;

import com.vendora.review.dto.DtoStoreReviewRequest;
import com.vendora.review.dto.DtoStoreReview;
import com.vendora.review.dto.DtoStoreScore;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface IStoreReviewService {

    DtoStoreReview createStoreReview(DtoStoreReviewRequest request, Long userId);

    RestPageableEntity<DtoStoreReview> getStoreReviews(Long storeId, RestPageableRequest request);

    DtoStoreScore getStoreScore(Long storeId);

    RestPageableEntity<DtoStoreReview> getMyStoreReviews(Long userId, RestPageableRequest request);
}
