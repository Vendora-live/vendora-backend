package com.vendora.checkout.internal;

import com.vendora.order.domain.Order;
import com.vendora.payment.domain.Payment;
import com.vendora.order.domain.OrderStatus;
import com.vendora.order.internal.OrderRepository;
import com.vendora.payment.internal.PaymentRepository;
import com.vendora.order.IOrderService;
import com.vendora.payment.PaymentReconciler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Orders still unpaid after the timeout are cancelled: stock and coupon reservation come back.
 * Stripe is asked first, so a paid order (lost webhook) is marked PAID instead, and an open
 * payment is closed so the buyer cannot pay a cancelled order.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UnpaidOrderExpiry {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentReconciler paymentReconciler;
    private final IOrderService orderService;

    @Value("${app.orders.unpaid-timeout-minutes:30}")
    private long timeoutMinutes = 30;

    @Scheduled(fixedDelayString = "${app.orders.expiry-delay-ms:300000}",
            initialDelayString = "${app.orders.expiry-initial-delay-ms:120000}")
    public void expireUnpaidOrders() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(timeoutMinutes);
        for (Order order : orderRepository.findByStatusAndParentOrderIsNullAndOrderDateBefore(OrderStatus.PENDING, cutoff)) {
            try {
                Payment payment = paymentRepository.findByOrderId(order.getId()).orElse(null);
                if (payment != null && !paymentReconciler.closeIfUnpaid(payment)) continue;
                if (orderService.expireUnpaidOrder(order.getId())) {
                    log.info("[Order] Order {} not paid within {} min - cancelled", order.getId(), timeoutMinutes);
                }
            } catch (Exception e) {
                log.warn("[Order] Could not expire unpaid order {}: {}", order.getId(), e.getMessage());
            }
        }
    }
}
