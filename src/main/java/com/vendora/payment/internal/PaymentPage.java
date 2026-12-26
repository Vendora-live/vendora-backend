package com.vendora.payment.internal;

import com.vendora.payment.domain.PaymentProvider;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** An opened payment page that cannot be closed, so it may still be paid after we stopped waiting for it. */
@Entity
@Table(name = "payment_pages")
@Getter
@Setter
@NoArgsConstructor
public class PaymentPage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentProvider provider;

    @Column(nullable = false)
    private String providerRef;

    @Column(nullable = false)
    private LocalDateTime payableUntil;

    PaymentPage(Long orderId, PaymentProvider provider, String providerRef, LocalDateTime payableUntil) {
        this.orderId = orderId;
        this.provider = provider;
        this.providerRef = providerRef;
        this.payableUntil = payableUntil;
    }
}
