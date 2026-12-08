package com.vendora.dto.response;

import lombok.Data;

@Data
public class DtoStoreScore {

    private Long storeId;
    private Double averageDeliveryRating;
    private Double averageCommunicationRating;
    private Double averagePackagingRating;
    private Double overallRating;
    private Long totalReviews;
}
