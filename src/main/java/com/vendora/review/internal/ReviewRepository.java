package com.vendora.review.internal;

import com.vendora.review.domain.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByUserIdAndProductId(Long userId, Long productId);

    Page<Review> findByProductIdOrderByCreatedAtDesc(Long productId, Pageable pageable);

    Page<Review> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @Query("SELECT r FROM Review r JOIN r.product p WHERE p.store.id = :storeId")
    Page<Review> findReviewByStoreId(@Param("storeId") Long storeId, Pageable pageable);

    interface RatingStats {
        Long getProductId();
        Double getAverage();
        Long getCount();
    }

    @Query("SELECT r.product.id AS productId, AVG(r.starRating) AS average, COUNT(r) AS count " +
            "FROM Review r WHERE r.product.id IN :productIds GROUP BY r.product.id")
    List<RatingStats> findRatingStats(@Param("productIds") Collection<Long> productIds);

    @Modifying
    @Query("DELETE FROM Review r WHERE r.user.id = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);
}
