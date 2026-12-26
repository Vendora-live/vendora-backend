package com.vendora.refund.internal;

import com.vendora.refund.dto.DtoRefundRequest;
import com.vendora.refund.dto.DtoRejectRefundRequest;
import com.vendora.refund.dto.DtoRefundResponse;
import com.vendora.account.domain.User;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.payment.domain.Payment;
import com.vendora.refund.domain.RefundRequest;
import com.vendora.order.domain.OrderStatus;
import com.vendora.refund.domain.RefundRequestStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.IUserService;
import com.vendora.order.IOrderService;
import com.vendora.payment.PaymentRecords;
import com.vendora.payment.RefundOutcome;
import com.vendora.store.IStoreService;
import com.vendora.refund.IRefundService;
import com.vendora.refund.RefundDecided;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class RefundServiceImpl implements IRefundService {

    private final RefundRequestRepository refundRequestRepository;
    private final IOrderService orderService;
    private final PaymentRecords paymentRecords;
    private final IUserService userService;
    private final IStoreService storeService;
    private final RefundRequestMapper refundRequestMapper;
    private final RefundExecution refundExecution;
    private final ApplicationEventPublisher events;
    private final EntityManager entityManager;
    private final TransactionTemplate transaction;

    public RefundServiceImpl(RefundRequestRepository refundRequestRepository, IOrderService orderService,
                             PaymentRecords paymentRecords, IUserService userService, IStoreService storeService,
                             RefundRequestMapper refundRequestMapper, RefundExecution refundExecution,
                             ApplicationEventPublisher events, EntityManager entityManager,
                             PlatformTransactionManager txManager) {
        this.refundRequestRepository = refundRequestRepository;
        this.orderService = orderService;
        this.paymentRecords = paymentRecords;
        this.userService = userService;
        this.storeService = storeService;
        this.refundRequestMapper = refundRequestMapper;
        this.refundExecution = refundExecution;
        this.events = events;
        this.entityManager = entityManager;
        this.transaction = new TransactionTemplate(txManager);
    }

    private static final int REFUND_WINDOW_DAYS = 7;

    @Override
    @Transactional
    public DtoRefundResponse createRefundRequest(DtoRefundRequest request, Long userId) {
        User user = userService.getUser(userId);

        OrderItem orderItem = orderService.findOrderItemOfUser(request.getOrderItemId(), userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.REFUND_NOT_ITEM_OWNER, request.getOrderItemId().toString())));

        Order subOrder = orderItem.getOrder();

        if (subOrder.getStatus() != OrderStatus.DELIVERED) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_NOT_DELIVERED, subOrder.getId().toString()));
        }

        if (subOrder.getDeliveredAt() == null ||
                subOrder.getDeliveredAt().plusDays(REFUND_WINDOW_DAYS).isBefore(LocalDateTime.now())) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_WINDOW_EXPIRED, subOrder.getId().toString()));
        }

        // Two taps at once must not create two requests, each of which could be refunded.
        orderService.lockMasterOrder(subOrder.getParentOrder().getId());
        // FAILED counts too: the seller can approve it again.
        boolean activeRequestExists = refundRequestRepository.existsByOrderItemIdAndStatusIn(
                orderItem.getId(),
                List.of(RefundRequestStatus.PENDING, RefundRequestStatus.APPROVED,
                        RefundRequestStatus.FAILED, RefundRequestStatus.REFUNDED)
        );
        if (activeRequestExists) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_ALREADY_EXISTS, orderItem.getId().toString()));
        }

        BigDecimal refundAmount = orderItem.getPrice()
                .multiply(BigDecimal.valueOf(orderItem.getQuantity()))
                .subtract(orderItem.getDiscountAmount());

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
        userService.getUser(userId);

        if (!storeService.isOwner(storeId, userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, null));
        }

        Pageable pageable = PagerUtil.toPageable(request);
        Page<RefundRequest> page = refundRequestRepository.findByStoreIdOrderByCreatedAtDesc(storeId, pageable);
        return PagerUtil.toPageableResponse(page, page.getContent().stream().map(refundRequestMapper::toDto).toList());
    }

    /** Three steps, see {@link RefundExecution}: approve (saved), send the money, record the answer. */
    @Override
    public DtoRefundResponse approveRefund(Long refundId, Long storeId, Long userId) {
        RefundExecution.Instruction instruction = transaction.execute(status -> approve(refundId, storeId, userId));

        RefundOutcome outcome = refundExecution.execute(instruction);
        if (outcome.result() == RefundOutcome.Result.REJECTED) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_STRIPE_FAILED, refundId.toString()));
        }
        return transaction.execute(status -> refundRequestMapper.toDto(refundRequestRepository.findById(refundId).orElseThrow()));
    }

    private RefundExecution.Instruction approve(Long refundId, Long storeId, Long userId) {
        RefundRequest refundRequest = lockVerifiedRefundRequest(refundId, storeId, userId,
                RefundRequestStatus.PENDING, RefundRequestStatus.FAILED);
        Long masterOrderId = refundRequest.getSubOrder().getParentOrder().getId();

        Payment payment = paymentRecords.findCurrent(masterOrderId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.NO_PAYMENT_FOUND, masterOrderId.toString())));

        if (refundRequest.getRefundAmount().signum() > 0) { // a coupon can make an item free
            if (payment.getPaymentIntentId() == null) {
                throw new BaseException(new ErrorMessage(MessageType.REFUND_STRIPE_FAILED, refundId.toString()));
            }

            // Orders from before the discount was spread over items carry item discounts of 0:
            // never send more than what is left of the payment.
            BigDecimal remaining = payment.getAmount()
                    .subtract(refundRequestRepository.sumCommittedAmount(masterOrderId, refundId));
            if (remaining.signum() <= 0) {
                throw new BaseException(new ErrorMessage(MessageType.REFUND_EXCEEDS_PAYMENT, refundId.toString()));
            }
            refundRequest.setRefundAmount(refundRequest.getRefundAmount().min(remaining));
        }

        if (refundRequest.getStatus() == RefundRequestStatus.FAILED) {
            refundRequest.setAttempt(refundRequest.getAttempt() + 1); // clearly refused before: a new try needs a new key
        }
        refundRequest.setStatus(RefundRequestStatus.APPROVED);
        refundRequest.setProcessingSince(LocalDateTime.now());
        refundRequestRepository.save(refundRequest);
        return RefundExecution.Instruction.of(refundRequest, payment);
    }

    @Override
    @Transactional
    public DtoRefundResponse rejectRefund(Long refundId, DtoRejectRefundRequest request, Long storeId, Long userId) {
        RefundRequest refundRequest = lockVerifiedRefundRequest(refundId, storeId, userId, RefundRequestStatus.PENDING);

        refundRequest.setStatus(RefundRequestStatus.REJECTED);
        refundRequest.setRejectionReason(request.getRejectionReason());

        DtoRefundResponse response = refundRequestMapper.toDto(refundRequestRepository.save(refundRequest));
        events.publishEvent(RefundDecided.of(refundRequest.getId(), refundRequest.getStatus()));
        return response;
    }

    @Override
    public RestPageableEntity<DtoRefundResponse> getAllRefundRequests(RestPageableRequest request) {
        Pageable pageable = PagerUtil.toPageable(request);
        Page<RefundRequest> page = refundRequestRepository.findAllByOrderByCreatedAtDesc(pageable);
        return PagerUtil.toPageableResponse(page, page.getContent().stream().map(refundRequestMapper::toDto).toList());
    }

    @Override
    public long countByStoreIdAndStatus(Long storeId, RefundRequestStatus status) {
        return refundRequestRepository.countByStoreIdAndStatus(storeId, status);
    }

    @Override
    public Optional<RefundRequest> findEntityById(Long refundId) {
        return refundRequestRepository.findById(refundId);
    }

    @Override
    public Optional<Long> findBuyerId(Long refundId) {
        return refundRequestRepository.findBuyerId(refundId);
    }

    @Override
    public Optional<Long> findMasterOrderId(Long refundId) {
        return refundRequestRepository.findMasterOrderId(refundId);
    }

    /** Locks the master order, so approve and reject of the same request never overlap. Call inside a transaction. */
    private RefundRequest lockVerifiedRefundRequest(Long refundId, Long storeId, Long userId,
                                                    RefundRequestStatus... allowed) {
        userService.getUser(userId);

        if (!storeService.isOwner(storeId, userId)) {
            throw new BaseException(new ErrorMessage(MessageType.STORE_OWNER_MISMATCH, storeId.toString()));
        }

        Long masterOrderId = refundRequestRepository.findMasterOrderId(refundId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.REFUND_REQUEST_NOT_FOUND, refundId.toString())));
        orderService.lockMasterOrder(masterOrderId);
        RefundRequest refundRequest = refundRequestRepository.findById(refundId).orElseThrow();
        entityManager.refresh(refundRequest);

        if (!refundRequest.getSubOrder().getStore().getId().equals(storeId)) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_STORE_MISMATCH, refundId.toString()));
        }

        if (!List.of(allowed).contains(refundRequest.getStatus())) {
            throw new BaseException(new ErrorMessage(MessageType.REFUND_NOT_PENDING, refundId.toString()));
        }

        return refundRequest;
    }
}
