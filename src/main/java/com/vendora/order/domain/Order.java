package com.vendora.order.domain;

import com.vendora.account.domain.Address;
import com.vendora.account.domain.User;
import com.vendora.shared.BaseEntity;
import com.vendora.store.domain.Store;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Order extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Setter(AccessLevel.NONE)
    private OrderStatus status = OrderStatus.PENDING;

    @Column(precision = 10, scale = 2)
    private BigDecimal grandTotal;

    private LocalDateTime orderDate;

    @Column(precision = 10, scale = 2)
    private BigDecimal shippingCost;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id")
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_order_id")
    private Order parentOrder;

    @OneToMany(mappedBy = "parentOrder", cascade = CascadeType.ALL)
    private List<Order> subOrders = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> orderItems = new ArrayList<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "address_id", nullable = false)
    private Address address;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    @Column(length = 50)
    private String appliedCouponCode;

    @Column(precision = 10, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(precision = 10, scale = 2)
    private BigDecimal subtotal;

    // --- status transitions: SubOrderState decides, the parent master order follows ---

    public void markPaid() {
        transition(SubOrderState::pay);
    }

    public void markShipped() {
        transition(SubOrderState::ship);
    }

    /** Last shipment cancelled: back to PAID. */
    public void markShipmentsCancelled() {
        transition(SubOrderState::unship);
    }

    public void markDelivered(boolean allShipments) {
        transition(state -> state.deliver(allShipments));
        if (status == OrderStatus.DELIVERED) {
            deliveredAt = LocalDateTime.now();
        }
    }

    public void markRefunded(boolean allItems) {
        transition(state -> state.refund(allItems));
    }

    public void cancel() {
        transition(SubOrderState::cancel);
    }

    private void transition(java.util.function.Function<SubOrderState, OrderStatus> operation) {
        if (subOrders != null && !subOrders.isEmpty()) {
            throw new IllegalStateException("Order " + id + " has sub-orders: change the status on the sub-orders");
        }
        status = operation.apply(SubOrderState.of(status));
        if (parentOrder != null) {
            parentOrder.recomputeFromSubOrders();
        }
    }

    /** protected, not private: parentOrder may be a lazy Hibernate proxy, which only forwards non-private calls. */
    protected void recomputeFromSubOrders() {
        status = MasterOrderStatus.from(subOrders.stream().map(Order::getStatus).toList());
    }
}
