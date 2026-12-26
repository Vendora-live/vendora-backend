package com.vendora.refund.domain;

import com.vendora.account.domain.User;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.shared.BaseEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import org.hibernate.annotations.ColumnDefault;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "refund_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RefundRequest extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sub_order_id", nullable = false)
    private Order subOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_item_id", nullable = false)
    private OrderItem orderItem;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RefundRequestStatus status = RefundRequestStatus.PENDING;

    @Column(columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal refundAmount;

    @Column
    private String providerRefundId;

    /** Set while the provider's answer is awaited (status APPROVED). */
    @Column
    private LocalDateTime processingSince;

    /** When the job last sent it again; null = only the first try so far. */
    @Column
    private LocalDateTime askedAgainAt;

    /** Part of the idempotency key; grows only after the provider clearly refused. */
    @Column(nullable = false)
    @ColumnDefault("1")
    private int attempt = 1;
}
