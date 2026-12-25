package com.vendora.payment.internal;

import com.vendora.payment.domain.PaymentProvider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface PaymentPageRepository extends JpaRepository<PaymentPage, Long> {

    Optional<PaymentPage> findByProviderAndProviderRef(PaymentProvider provider, String providerRef);

    /** A query, because the webhook and the returning buyer may both remove the same page. */
    @Transactional
    @Modifying
    @Query("DELETE FROM PaymentPage p WHERE p.id = :id")
    void forget(@Param("id") Long id);
}
