package com.vendora.coupon.internal;

import com.vendora.coupon.domain.Coupon;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CouponRepository extends JpaRepository<Coupon, Long> {

    Optional<Coupon> findByCodeIgnoreCase(String code);

    /** Same lookup, but the row stays locked until the transaction ends (order placement). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Coupon> findForUpdateByCodeIgnoreCase(String code);

    /** One atomic increment: concurrent payments of different orders must not overwrite each other's count. */
    @Modifying
    @Query("UPDATE Coupon c SET c.usageCount = c.usageCount + 1 WHERE c.id = :id")
    int incrementUsageCount(@Param("id") Long id);

    Page<Coupon> findByStoreIdOrderByCreatedAtDesc(Long storeId, Pageable pageable);

    boolean existsByCodeIgnoreCase(String code);
}
