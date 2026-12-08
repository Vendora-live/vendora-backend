package com.vendora.repositories;

import com.vendora.entities.CouponUsage;
import com.vendora.enums.CouponUsageStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CouponUsageRepository extends JpaRepository<CouponUsage, Long> {

    boolean existsByCouponIdAndUserId(Long couponId, Long userId);

    Optional<CouponUsage> findByOrderId(Long orderId);

    long countByCouponIdAndStatus(Long couponId, CouponUsageStatus status);
}
