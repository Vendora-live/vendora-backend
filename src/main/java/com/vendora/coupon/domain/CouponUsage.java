package com.vendora.coupon.domain;

import com.vendora.account.domain.User;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "coupon_usages", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"coupon_id", "user_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CouponUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "coupon_id", nullable = false)
    private Coupon coupon;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    private Long orderId;

    // Existing rows were counted at order time, so they default to USED.
    @Enumerated(EnumType.STRING)
    // @ColumnDefault, not columnDefinition: ddl-auto=update re-issues columnDefinition as an
    // invalid "ALTER ... SET DATA TYPE varchar(16) default ..." on every start.
    @ColumnDefault("'USED'")
    @Column(nullable = false, length = 16)
    private CouponUsageStatus status = CouponUsageStatus.RESERVED;

    @Column(nullable = false)
    private LocalDateTime usedAt = LocalDateTime.now();
}
