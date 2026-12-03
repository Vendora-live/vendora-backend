package com.vendora.services.impl;

import com.vendora.dto.request.DtoStoreReviewRequest;
import com.vendora.dto.response.DtoStoreReview;
import com.vendora.dto.response.DtoStoreScore;
import com.vendora.entities.Store;
import com.vendora.entities.StoreReview;
import com.vendora.entities.User;
import com.vendora.enums.OrderStatus;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.mapper.StoreReviewMapper;
import com.vendora.repositories.OrderRepository;
import com.vendora.repositories.StoreRepository;
import com.vendora.repositories.StoreReviewRepository;
import com.vendora.repositories.UserRepository;
import com.vendora.services.IStoreReviewService;
import com.vendora.utils.PagerUtil;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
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
    private final OrderRepository orderRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final StoreReviewMapper storeReviewMapper;

    @Override
    @Transactional
    public DtoStoreReview createStoreReview(DtoStoreReviewRequest request, Long userId) {
        if (storeReviewRepository.existsByUserIdAndStoreId(userId, request.getStoreId())) {
            throw new BaseException(new ErrorMessage(MessageType.STORE_ALREADY_REVIEWED, request.getStoreId().toString()));
        }

        boolean canReview = orderRepository.hasUserReceivedOrderFromStore(userId, request.getStoreId(), OrderStatus.DELIVERED);
        if (!canReview) {
            throw new BaseException(new ErrorMessage(MessageType.CAN_NOT_REVIEW_THIS_STORE, request.getStoreId().toString()));
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

        Store store = storeRepository.findById(request.getStoreId())
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.STORE_NOT_FOUND, request.getStoreId().toString())));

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
        storeRepository.findById(storeId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.STORE_NOT_FOUND, storeId.toString())));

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
