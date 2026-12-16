package com.vendora.review.internal;

import com.vendora.review.domain.StoreReview;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface StoreReviewRepository extends JpaRepository<StoreReview, Long> {

    boolean existsByUserIdAndStoreId(Long userId, Long storeId);

    Page<StoreReview> findByStoreIdOrderByCreatedAtDesc(Long storeId, Pageable pageable);

    Page<StoreReview> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @Query("SELECT AVG(sr.deliveryRating) FROM StoreReview sr WHERE sr.store.id = :storeId")
    Double getAverageDeliveryRating(@Param("storeId") Long storeId);

    @Query("SELECT AVG(sr.communicationRating) FROM StoreReview sr WHERE sr.store.id = :storeId")
    Double getAverageCommunicationRating(@Param("storeId") Long storeId);

    @Query("SELECT AVG(sr.packagingRating) FROM StoreReview sr WHERE sr.store.id = :storeId")
    Double getAveragePackagingRating(@Param("storeId") Long storeId);

    Long countByStoreId(Long storeId);
}
