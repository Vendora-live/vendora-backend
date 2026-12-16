package com.vendora.review.internal;

import com.vendora.review.dto.DtoStoreReviewRequest;
import com.vendora.review.dto.DtoStoreReview;
import com.vendora.review.dto.DtoStoreScore;
import com.vendora.store.domain.Store;
import com.vendora.review.domain.StoreReview;
import com.vendora.account.domain.User;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.order.IOrderService;
import com.vendora.store.IStoreService;
import com.vendora.account.IUserService;
import com.vendora.review.IStoreReviewService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class StoreReviewServiceImpl implements IStoreReviewService {

    private final StoreReviewRepository storeReviewRepository;
    private final IOrderService orderService;
    private final IStoreService storeService;
    private final IUserService userService;
    private final StoreReviewMapper storeReviewMapper;

    @Override
    @Transactional
    public DtoStoreReview createStoreReview(DtoStoreReviewRequest request, Long userId) {
        if (storeReviewRepository.existsByUserIdAndStoreId(userId, request.getStoreId())) {
            throw new BaseException(new ErrorMessage(MessageType.STORE_ALREADY_REVIEWED, request.getStoreId().toString()));
        }

        boolean canReview = orderService.hasUserReceivedOrderFromStore(userId, request.getStoreId());
        if (!canReview) {
            throw new BaseException(new ErrorMessage(MessageType.CAN_NOT_REVIEW_THIS_STORE, request.getStoreId().toString()));
        }

        User user = userService.getUser(userId);

        Store store = storeService.getStore(request.getStoreId());

        StoreReview review = new StoreReview();
        review.setUser(user);
        review.setStore(store);
        review.setDeliveryRating(request.getDeliveryRating());
        review.setCommunicationRating(request.getCommunicationRating());
        review.setPackagingRating(request.getPackagingRating());
        review.setCommentText(request.getCommentText());

        return storeReviewMapper.toDto(storeReviewRepository.save(review));
    }

    @Override
    public RestPageableEntity<DtoStoreReview> getStoreReviews(Long storeId, RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }
        Pageable pageable = PagerUtil.toPageable(request);
        Page<StoreReview> page = storeReviewRepository.findByStoreIdOrderByCreatedAtDesc(storeId, pageable);
        List<DtoStoreReview> dtoList = page.getContent().stream().map(storeReviewMapper::toDto).toList();
        return PagerUtil.toPageableResponse(page, dtoList);
    }

    @Override
    public DtoStoreScore getStoreScore(Long storeId) {
        storeService.getStore(storeId);

        Double delivery = storeReviewRepository.getAverageDeliveryRating(storeId);
        Double communication = storeReviewRepository.getAverageCommunicationRating(storeId);
        Double packaging = storeReviewRepository.getAveragePackagingRating(storeId);
        Long total = storeReviewRepository.countByStoreId(storeId);

        DtoStoreScore score = new DtoStoreScore();
        score.setStoreId(storeId);
        score.setAverageDeliveryRating(delivery != null ? Math.round(delivery * 10.0) / 10.0 : 0.0);
        score.setAverageCommunicationRating(communication != null ? Math.round(communication * 10.0) / 10.0 : 0.0);
        score.setAveragePackagingRating(packaging != null ? Math.round(packaging * 10.0) / 10.0 : 0.0);
        score.setTotalReviews(total);

        double overall = 0.0;
        if (delivery != null && communication != null && packaging != null) {
            overall = Math.round(((delivery + communication + packaging) / 3.0) * 10.0) / 10.0;
        }
        score.setOverallRating(overall);

        return score;
    }

    @Override
    public RestPageableEntity<DtoStoreReview> getMyStoreReviews(Long userId, RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }
        Pageable pageable = PagerUtil.toPageable(request);
        Page<StoreReview> page = storeReviewRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        List<DtoStoreReview> dtoList = page.getContent().stream().map(storeReviewMapper::toDto).toList();
        return PagerUtil.toPageableResponse(page, dtoList);
    }
}
