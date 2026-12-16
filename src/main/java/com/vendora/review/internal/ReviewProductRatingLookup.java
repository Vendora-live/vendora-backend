package com.vendora.review.internal;

import com.vendora.catalog.ProductRatingLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ReviewProductRatingLookup implements ProductRatingLookup {

    private final ReviewRepository reviewRepository;

    @Override
    public Map<Long, Rating> ratingsOf(Collection<Long> productIds) {
        return reviewRepository.findRatingStats(productIds).stream()
                .collect(Collectors.toMap(ReviewRepository.RatingStats::getProductId,
                        s -> new Rating(s.getAverage(), s.getCount())));
    }
}
