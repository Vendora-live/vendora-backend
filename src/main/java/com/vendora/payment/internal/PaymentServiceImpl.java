package com.vendora.payment.internal;

import com.vendora.payment.dto.DtoPaymentRequest;
import com.vendora.payment.dto.DtoPayment;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.domain.PaymentMethod;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.notification.OrderMailItem;
import com.vendora.payment.domain.Payment;
import com.vendora.notification.IEmailService;
import com.vendora.order.IOrderService;
import com.vendora.payment.IPaymentService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.net.Webhook;
import com.vendora.payment.dto.DtoPaymentIntentResponse;
import com.vendora.coupon.CouponReservation;
import com.vendora.payment.PaymentReconciler;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Transactional
@RequiredArgsConstructor
public class PaymentServiceImpl implements IPaymentService {

    private final PaymentRepository paymentRepository;
    private final IOrderService orderService;
    private final IEmailService emailService;
    private final PaymentMapper paymentMapper;
    private final PaymentReconciler paymentReconciler;
    private final CouponReservation couponReservation;

    @Value("${stripe.secret.key}")
    private String stripeSecretKey;

    @Value("${stripe.webhook.secret}")
    private String stripeWebhookSecret;

    @Value("${app.frontend.base-url}")
    private String frontendBaseUrl;

    private String createStripeCheckoutSession(Order order) throws StripeException {
        Stripe.apiKey = stripeSecretKey;

        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(frontendBaseUrl + "/individual/orders?payment=success&orderId=" + order.getId())
                .setCancelUrl(frontendBaseUrl + "/individual/orders?payment=cancel&orderId=" + order.getId())
                .setCustomerEmail(order.getUser().getEmail())
                .putMetadata("orderId", order.getId().toString())
                .setPaymentIntentData(
                        SessionCreateParams.PaymentIntentData.builder()
                                .putMetadata("orderId", order.getId().toString())
                                .build()
                )
                .addLineItem(
                        SessionCreateParams.LineItem.builder()
                                .setQuantity(1L)
                                .setPriceData(
                                        SessionCreateParams.LineItem.PriceData.builder()
                                                .setCurrency("try")
                                                .setUnitAmount(order.getGrandTotal().multiply(BigDecimal.valueOf(100)).longValue())
                                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                                        .setName("Order #" + order.getId())
                                                        .build())
                                                .build())
                                .build())
                .build();

        Session session = Session.create(params);
        return session.getId();
    }

    private Order getOwnedOrder(Long orderId, Long userId) {
        Order order = orderService.findEntityOrderById(orderId);
        if (!order.getUser().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, "You can not access this order's payment."));
        }
        return order;
    }

    @Override
    public DtoPayment createPayment(DtoPaymentRequest request, Long userId) {
        Order order = getOwnedOrder(request.getOrderId(), userId);

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BaseException(new ErrorMessage(MessageType.ORDER_ALREADY_CANCELLED, order.getId().toString()));
        }

        try {
            Payment existingPayment = paymentRepository.findByOrderId(order.getId()).orElse(null);

            if (existingPayment != null) {
                PaymentStatus currentStatus = existingPayment.getStatus();

                if (currentStatus == PaymentStatus.SUCCESS ||
                        currentStatus == PaymentStatus.PARTIALLY_REFUNDED ||
                        currentStatus == PaymentStatus.REFUNDED) {
                    throw new BaseException(new ErrorMessage(MessageType.PAYMENT_ALREADY_COMPLETED, request.getOrderId().toString()));
                }

                // Lost webhook: Stripe already took the money. Mark it paid, never open a 2nd checkout.
                if (paymentReconciler.reconcile(existingPayment)) {
                    throw new BaseException(new ErrorMessage(MessageType.PAYMENT_ALREADY_COMPLETED, request.getOrderId().toString()));
                }

                if (currentStatus == PaymentStatus.PENDING || currentStatus == PaymentStatus.FAILED) {
                    String newSessionId = createStripeCheckoutSession(order);
                    existingPayment.setTransactionKey(newSessionId);
                    existingPayment.setStatus(PaymentStatus.PENDING);
                    existingPayment.setUpdatedAt(LocalDateTime.now());
                    existingPayment.setPaymentMethod(request.getPaymentMethod() != null ? request.getPaymentMethod() : PaymentMethod.CREDIT_CARD);
                    existingPayment.setAmount(order.getGrandTotal());

                    Payment updatedPayment = paymentRepository.save(existingPayment);
                    return paymentMapper.toDto(updatedPayment);
                }
            }

            String sessionId = createStripeCheckoutSession(order);

            Payment newPayment = new Payment();
            newPayment.setCreatedAt(LocalDateTime.now());
            newPayment.setUpdatedAt(LocalDateTime.now());
            newPayment.setOrder(order);
            newPayment.setAmount(order.getGrandTotal());
            newPayment.setPaymentMethod(request.getPaymentMethod() != null ? request.getPaymentMethod() : PaymentMethod.CREDIT_CARD);
            newPayment.setTransactionKey(sessionId);
            newPayment.setStatus(PaymentStatus.PENDING);

            Payment savedPayment = paymentRepository.save(newPayment);
            return paymentMapper.toDto(savedPayment);

        } catch (StripeException e) {
            throw new RuntimeException("Stripe session creation failed", e);
        }
    }

    @Override
    public DtoPayment findPaymentByOrderId(Long orderId, Long userId) {
        getOwnedOrder(orderId, userId);
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.NO_PAYMENT_FOUND_FOR_THIS_ORDER, orderId.toString())));

        return paymentMapper.toDto(payment);
    }

    @Override
    public RestPageableEntity<DtoPayment> findPaymentsByUserId(Long userId, Long callerId, RestPageableRequest request) {
        if (!userId.equals(callerId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, "You can not view another user's payments."));
        }
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Payment> paymentPage = paymentRepository.findByUserId(userId, pageable);

        List<DtoPayment> dtoList = paymentPage.getContent().stream()
                .map(paymentMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(paymentPage, dtoList);
    }

    @Override
    public boolean hasSuccessfulPayment(Long orderId, Long userId) {
        getOwnedOrder(orderId, userId);
        return paymentRepository.findByOrderId(orderId).stream()
                .anyMatch(p -> p.getStatus() == PaymentStatus.SUCCESS);
    }

    @Override
    @Transactional
    public DtoPayment updatePaymentStatus(Long orderId, PaymentStatus newStatus, String transactionKey, String paymentIntentId) {
        Payment payment = paymentRepository.findByOrderIdAndStatus(orderId, PaymentStatus.PENDING)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.NO_PAYMENT_FOUND_FOR_THIS_ORDER, orderId.toString())));

        payment.setStatus(newStatus);
        if (transactionKey != null) {
            payment.setTransactionKey(transactionKey);
        }
        if (paymentIntentId != null) {
            payment.setPaymentIntentId(paymentIntentId);
        }

        if (newStatus == PaymentStatus.SUCCESS) {
            confirmAllOrdersAsPaid(payment.getOrder());
        }

        return paymentMapper.toDto(paymentRepository.save(payment));
    }

    private void confirmAllOrdersAsPaid(Order masterOrder) {
        boolean hasSubOrders = masterOrder.getSubOrders() != null && !masterOrder.getSubOrders().isEmpty();
        if (!hasSubOrders) {
            masterOrder.markPaid();
        }
        couponReservation.confirm(masterOrder.getId());

        // Mails are @Async: hand them plain values read here, never entities (see OrderMailItem).
        List<OrderMailItem> allItems = new ArrayList<>();

        if (hasSubOrders) {
            for (Order subOrder : masterOrder.getSubOrders()) {
                subOrder.markPaid(); // the master follows

                List<OrderMailItem> storeItems = subOrder.getOrderItems() == null ? List.of()
                        : subOrder.getOrderItems().stream().map(PaymentServiceImpl::toMailItem).toList();
                allItems.addAll(storeItems);

                if (subOrder.getStore() != null && subOrder.getStore().getOwner() != null) {
                    emailService.sendNewOrderNotificationToStore(
                            subOrder.getStore().getOwner().getEmail(),
                            masterOrder.getId().toString(),
                            storeItems,
                            subOrder.getStore().getOwner().getPreferredLanguage()
                    );
                }
            }
        }

        emailService.sendOrderConfirmationEmail(
                masterOrder.getUser().getEmail(),
                masterOrder.getId().toString(),
                masterOrder.getGrandTotal(),
                allItems,
                masterOrder.getUser().getPreferredLanguage()
        );
    }

    /** Call inside the transaction (reads the product name). */
    private static OrderMailItem toMailItem(OrderItem item) {
        return new OrderMailItem(item.getProduct().getName(), item.getQuantity(), item.getPrice());
    }

    @Override
    public DtoPaymentIntentResponse createPaymentIntent(Long orderId, Long userId) {
        Order order = getOwnedOrder(orderId, userId);

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BaseException(new ErrorMessage(MessageType.ORDER_ALREADY_CANCELLED, orderId.toString()));
        }

        Optional<Payment> existing = paymentRepository.findByOrderId(orderId);
        existing.ifPresent(p -> {
            if (p.getStatus() == PaymentStatus.SUCCESS
                    || p.getStatus() == PaymentStatus.PARTIALLY_REFUNDED
                    || p.getStatus() == PaymentStatus.REFUNDED) {
                throw new BaseException(new ErrorMessage(MessageType.PAYMENT_ALREADY_COMPLETED, orderId.toString()));
            }
        });

        try {
            Stripe.apiKey = stripeSecretKey;

            // Idempotency: one open PaymentIntent per order. Reusing it means a second
            // "Pay" tap (e.g. before the webhook arrives) can never charge twice.
            String openIntentId = existing
                    .filter(p -> p.getStatus() == PaymentStatus.PENDING)
                    .map(Payment::getTransactionKey)
                    .filter(key -> key != null && key.startsWith("pi_"))
                    .orElse(null);
            if (openIntentId != null) {
                PaymentIntent open = PaymentIntent.retrieve(openIntentId);
                switch (open.getStatus()) {
                    case "succeeded" -> {
                        // Charged but still PENDING here: the webhook was lost. Fix the order now.
                        paymentReconciler.markPaid(orderId, open.getId());
                        throw new BaseException(new ErrorMessage(MessageType.PAYMENT_ALREADY_COMPLETED, orderId.toString()));
                    }
                    case "processing" ->
                            throw new BaseException(new ErrorMessage(MessageType.PAYMENT_ALREADY_COMPLETED, orderId.toString()));
                    case "canceled" -> { /* create a fresh one below */ }
                    default -> {
                        return new DtoPaymentIntentResponse(open.getClientSecret(), open.getId());
                    }
                }
            }

            PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                    .setAmount(order.getGrandTotal().multiply(BigDecimal.valueOf(100)).longValue())
                    .setCurrency("try")
                    .setReceiptEmail(order.getUser().getEmail())
                    .putMetadata("orderId", orderId.toString())
                    .build();

            PaymentIntent intent = PaymentIntent.create(params);

            Payment payment = paymentRepository.findByOrderId(orderId).orElse(new Payment());
            payment.setOrder(order);
            payment.setAmount(order.getGrandTotal());
            payment.setPaymentMethod(PaymentMethod.CREDIT_CARD);
            payment.setTransactionKey(intent.getId());
            payment.setStatus(PaymentStatus.PENDING);
            if (payment.getCreatedAt() == null) payment.setCreatedAt(LocalDateTime.now());
            payment.setUpdatedAt(LocalDateTime.now());
            paymentRepository.save(payment);

            return new DtoPaymentIntentResponse(intent.getClientSecret(), intent.getId());
        } catch (StripeException e) {
            throw new RuntimeException("Stripe payment intent creation failed", e);
        }
    }

    @Override
    public void handleStripeWebhook(String payload, String sigHeader) {
        try {
            Stripe.apiKey = stripeSecretKey;

            Event event = Webhook.constructEvent(payload, sigHeader, stripeWebhookSecret);

            switch (event.getType()) {
                case "checkout.session.completed" -> {
                    if (event.getData().getObject() instanceof Session session) {
                        String orderIdStr = session.getMetadata().get("orderId");
                        if (orderIdStr != null) {
                            updatePaymentStatus(Long.parseLong(orderIdStr), PaymentStatus.SUCCESS, session.getId(), session.getPaymentIntent());
                        }
                    }
                }
                case "checkout.session.expired" -> {
                    if (event.getData().getObject() instanceof Session session) {
                        String orderIdStr = session.getMetadata().get("orderId");
                        if (orderIdStr != null) {
                            updatePaymentStatus(Long.parseLong(orderIdStr), PaymentStatus.FAILED, session.getId(), null);
                        }
                    }
                }
                case "payment_intent.succeeded" -> {
                    // Mobile Payment Sheet akışından gelen onay
                    StripeObject obj = event.getData().getObject();
                    if (obj instanceof PaymentIntent intent) {
                        String orderIdStr = intent.getMetadata().get("orderId");
                        if (orderIdStr != null) {
                            updatePaymentStatus(Long.parseLong(orderIdStr), PaymentStatus.SUCCESS,
                                    intent.getId(), intent.getId());
                        }
                    }
                }
                case "payment_intent.payment_failed" -> {
                    // Kart reddedildi/hata oluştu — session hâlâ açık, kullanıcı tekrar deneyebilir.
                    // Status FAILED'a çekilmez; checkout.session.expired bunu halleder.
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Webhook processing failed", e);
        }
    }

    @Override
    public void deleteForUser(Long userId) {
        paymentRepository.deleteAllByUserId(userId);
    }
}
