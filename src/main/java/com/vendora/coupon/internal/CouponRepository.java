package com.vendora.coupon.internal;

import com.vendora.coupon.domain.Coupon;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CouponRepository extends JpaRepository<Coupon, Long> {

    Optional<Coupon> findByCodeIgnoreCase(String code);

    Page<Coupon> findByStoreIdOrderByCreatedAtDesc(Long storeId, Pageable pageable);

    boolean existsByCodeIgnoreCase(String code);
}
