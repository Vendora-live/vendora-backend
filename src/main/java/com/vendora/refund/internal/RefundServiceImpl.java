package com.vendora.refund.internal;

import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.Refund;
import com.stripe.param.RefundCreateParams;
import com.vendora.refund.dto.DtoRefundRequest;
import com.vendora.refund.dto.DtoRejectRefundRequest;
import com.vendora.refund.dto.DtoRefundResponse;
import com.vendora.notification.dto.DtoSseNotification;
import com.vendora.account.domain.User;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.payment.domain.Payment;
import com.vendora.refund.domain.RefundRequest;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.refund.domain.RefundRequestStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.internal.UserRepository;
import com.vendora.order.internal.OrderRepository;
import com.vendora.payment.internal.PaymentRepository;
import com.vendora.catalog.IProductService;
import com.vendora.refund.IRefundService;
import com.vendora.notification.SseEmitterService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RefundServiceImpl implements IRefundService {

    private final RefundRequestRepository refundRequestRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final RefundRequestMapper refundRequestMapper;
    private final IProductService productService;
    private final SseEmitterService sseEmitterService;

    @Value("${stripe.secret.key}")
    private String stripeSecretKey;

    private static final int REFUND_WINDOW_DAYS = 7;

    @Override
    @Transactional
    public DtoRefundResponse createRefundRequest(DtoRefundRequest request, Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

        OrderItem orderItem = orderRepository.findOrderItemByIdAndUserId(request.getOrderItemId(), userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.REFUND_NOT_ITEM_OWNER, request.getOrderItemId().toString())));

        Order subOrder = orderItem.getOrder();

        if (subOrder.getStatus() != OrderStatus.DELIVERED) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_NOT_DELIVERED, subOrder.getId().toString()));
        }

        if (subOrder.getDeliveredAt() == null ||
                subOrder.getDeliveredAt().plusDays(REFUND_WINDOW_DAYS).isBefore(LocalDateTime.now())) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_WINDOW_EXPIRED, subOrder.getId().toString()));
        }

        boolean activeRequestExists = refundRequestRepository.existsByOrderItemIdAndStatusIn(
                orderItem.getId(),
                List.of(RefundRequestStatus.PENDING, RefundRequestStatus.APPROVED, RefundRequestStatus.REFUNDED)
        );
        if (activeRequestExists) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_ALREADY_EXISTS, orderItem.getId().toString()));
        }

        BigDecimal refundAmount = orderItem.getPrice()
                .multiply(BigDecimal.valueOf(orderItem.getQuantity()));

        RefundRequest refundRequest = new RefundRequest();
        refundRequest.setUser(user);
        refundRequest.setSubOrder(subOrder);
        refundRequest.setOrderItem(orderItem);
        refundRequest.setReason(request.getReason());
        refundRequest.setRefundAmount(refundAmount);
        refundRequest.setStatus(RefundRequestStatus.PENDING);

        return refundRequestMapper.toDto(refundRequestRepository.save(refundRequest));
    }

    @Override
    public RestPageableEntity<DtoRefundResponse> getMyRefundRequests(Long userId, RestPageableRequest request) {
        Pageable pageable = PagerUtil.toPageable(request);
        Page<RefundRequest> page = refundRequestRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        return PagerUtil.toPageableResponse(page, page.getContent().stream().map(refundRequestMapper::toDto).toList());
    }

    @Override
    public RestPageableEntity<DtoRefundResponse> getRefundRequestsByStore(Long storeId, Long userId, RestPageableRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

        if (!user.getStore().getId().equals(storeId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, null));
        }

        Pageable pageable = PagerUtil.toPageable(request);
        Page<RefundRequest> page = refundRequestRepository.findByStoreIdOrderByCreatedAtDesc(storeId, pageable);
        return PagerUtil.toPageableResponse(page, page.getContent().stream().map(refundRequestMapper::toDto).toList());
    }

    @Override
    @Transactional
    public DtoRefundResponse approveRefund(Long refundId, Long storeId, Long userId) {
        RefundRequest refundRequest = getVerifiedRefundRequest(refundId, storeId, userId);

        Order masterOrder = refundRequest.getSubOrder().getParentOrder();

        Payment payment = paymentRepository.findByOrderId(masterOrder.getId())
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.NO_PAYMENT_FOUND, masterOrder.getId().toString())));

        if (payment.getPaymentIntentId() == null) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_STRIPE_FAILED, refundId.toString()));
        }

        try {
            Stripe.apiKey = stripeSecretKey;
            RefundCreateParams params = RefundCreateParams.builder()
                    .setPaymentIntent(payment.getPaymentIntentId())
                    .setAmount(refundRequest.getRefundAmount().multiply(BigDecimal.valueOf(100)).longValue())
                    .build();
            Refund.create(params);
        } catch (StripeException e) {
            refundRequest.setStatus(RefundRequestStatus.FAILED);
            refundRequestRepository.save(refundRequest);
            throw new BaseException(new ErrorMessage(MessageType.REFUND_STRIPE_FAILED, e.getMessage()));
        }

        refundRequest.setStatus(RefundRequestStatus.REFUNDED);
        refundRequestRepository.save(refundRequest);

        productService.increaseStock(
                refundRequest.getOrderItem().getProduct().getId(),
                refundRequest.getOrderItem().getQuantity()
        );

        updateSubOrderRefundStatus(refundRequest.getSubOrder());
        updatePaymentRefundStatus(payment, masterOrder);

        sseEmitterService.sendToUser(refundRequest.getUser().getId(), "REFUND_APPROVED",
                new DtoSseNotification("REFUND_APPROVED", "Your refund request has been approved."));

        return refundRequestMapper.toDto(refundRequest);
    }

    @Override
    @Transactional
    public DtoRefundResponse rejectRefund(Long refundId, DtoRejectRefundRequest request, Long storeId, Long userId) {
        RefundRequest refundRequest = getVerifiedRefundRequest(refundId, storeId, userId);

        refundRequest.setStatus(RefundRequestStatus.REJECTED);
        refundRequest.setRejectionReason(request.getRejectionReason());

        DtoRefundResponse response = refundRequestMapper.toDto(refundRequestRepository.save(refundRequest));
        sseEmitterService.sendToUser(refundRequest.getUser().getId(), "REFUND_REJECTED",
                new DtoSseNotification("REFUND_REJECTED", "Your refund request has been rejected."));
        return response;
    }

    @Override
    public RestPageableEntity<DtoRefundResponse> getAllRefundRequests(RestPageableRequest request) {
        Pageable pageable = PagerUtil.toPageable(request);
        Page<RefundRequest> page = refundRequestRepository.findAllByOrderByCreatedAtDesc(pageable);
        return PagerUtil.toPageableResponse(page, page.getContent().stream().map(refundRequestMapper::toDto).toList());
    }

    private RefundRequest getVerifiedRefundRequest(Long refundId, Long storeId, Long userId) {
        User caller = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

        if (caller.getStore() == null || !caller.getStore().getId().equals(storeId)) {
            throw new BaseException(new ErrorMessage(MessageType.STORE_OWNER_MISMATCH, storeId.toString()));
        }

        RefundRequest refundRequest = refundRequestRepository.findById(refundId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.REFUND_REQUEST_NOT_FOUND, refundId.toString())));

        if (!refundRequest.getSubOrder().getStore().getId().equals(storeId)) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_STORE_MISMATCH, refundId.toString()));
        }

        if (refundRequest.getStatus() != RefundRequestStatus.PENDING) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_NOT_PENDING, refundId.toString()));
        }

        return refundRequest;
    }

    private void updateSubOrderRefundStatus(Order subOrder) {
        long totalItems = subOrder.getOrderItems().size();
        long refundedItems = refundRequestRepository.countRefundedBySubOrderId(subOrder.getId());

        if (refundedItems == 0) return;

        subOrder.setStatus(refundedItems >= totalItems ? OrderStatus.REFUNDED : OrderStatus.PARTIALLY_REFUNDED);
        orderRepository.save(subOrder);

        if (subOrder.getParentOrder() != null) {
            updateMasterOrderStatus(subOrder.getParentOrder());
        }
    }

    private void updateMasterOrderStatus(Order masterOrder) {
        List<OrderStatus> activeStatuses = masterOrder.getSubOrders().stream()
                .map(Order::getStatus)
                .filter(s -> s != OrderStatus.CANCELLED)
                .toList();

        if (activeStatuses.isEmpty()) return;

        boolean allSame = activeStatuses.stream().allMatch(s -> s == activeStatuses.get(0));
        if (allSame) {
            masterOrder.setStatus(activeStatuses.get(0));
            orderRepository.save(masterOrder);
            return;
        }

        boolean anyRefunded = activeStatuses.contains(OrderStatus.REFUNDED)
                || activeStatuses.contains(OrderStatus.PARTIALLY_REFUNDED);
        boolean anyDelivered = activeStatuses.contains(OrderStatus.DELIVERED);
        boolean anyShipped = activeStatuses.contains(OrderStatus.SHIPPED);

        if (anyRefunded) {
            masterOrder.setStatus(OrderStatus.PARTIALLY_REFUNDED);
        } else if (anyDelivered) {
            masterOrder.setStatus(OrderStatus.PARTIALLY_DELIVERED);
        } else if (anyShipped) {
            masterOrder.setStatus(OrderStatus.PARTIALLY_SHIPPED);
        } else {
            masterOrder.setStatus(OrderStatus.PENDING);
        }

        orderRepository.save(masterOrder);
    }

    private void updatePaymentRefundStatus(Payment payment, Order masterOrder) {
        BigDecimal totalRefunded = refundRequestRepository.sumRefundedAmountByMasterOrderId(masterOrder.getId());

        if (totalRefunded.compareTo(payment.getAmount()) >= 0) {
            payment.setStatus(PaymentStatus.REFUNDED);
        } else {
            payment.setStatus(PaymentStatus.PARTIALLY_REFUNDED);
        }
        paymentRepository.save(payment);
    }
}
