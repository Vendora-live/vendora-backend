package com.vendora.payment.internal;

import com.vendora.account.domain.Address;
import com.vendora.account.domain.User;
import com.vendora.payment.PaidInfo;
import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.IPaymentService;
import com.vendora.payment.PaymentCompletion;
import com.vendora.payment.PaymentProviderException;
import com.vendora.payment.PaymentReconciler;
import com.vendora.payment.PaymentRecords;
import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentMethod;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.payment.dto.DtoPayment;
import com.vendora.payment.dto.DtoPaymentIntentResponse;
import com.vendora.payment.dto.DtoPaymentRequest;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Starting a payment is not one transaction: read what is needed, talk to the provider with nothing locked
 * (it can take seconds), then lock the order and save.
 */
@Slf4j
@Service
public class PaymentServiceImpl implements IPaymentService {

    private static final String CURRENCY = "TRY";

    private final PaymentRepository paymentRepository;
    private final PaymentPageRepository paymentPages;
    private final PaymentRecords paymentRecords;
    private final IOrderService orderService;
    private final PaymentMapper paymentMapper;
    private final PaymentReconciler paymentReconciler;
    private final PaymentCompletion paymentCompletion;
    private final PaymentGateways gateways;
    private final TransactionTemplate transaction;
    private final String frontendBaseUrl;

    public PaymentServiceImpl(PaymentRepository paymentRepository, PaymentPageRepository paymentPages,
                              PaymentRecords paymentRecords,
                              IOrderService orderService, PaymentMapper paymentMapper,
                              PaymentReconciler paymentReconciler, PaymentCompletion paymentCompletion,
                              PaymentGateways gateways, PlatformTransactionManager txManager,
                              @Value("${app.frontend.base-url}") String frontendBaseUrl) {
        this.paymentRepository = paymentRepository;
        this.paymentPages = paymentPages;
        this.paymentRecords = paymentRecords;
        this.orderService = orderService;
        this.paymentMapper = paymentMapper;
        this.paymentReconciler = paymentReconciler;
        this.paymentCompletion = paymentCompletion;
        this.gateways = gateways;
        this.transaction = new TransactionTemplate(txManager);
        this.frontendBaseUrl = frontendBaseUrl;
    }

    private Order getOwnedOrder(Long orderId, Long userId) {
        Order order = orderService.findEntityOrderById(orderId);
        if (order.getParentOrder() != null) { // payments belong to the master order only
            throw error(MessageType.ORDER_NOT_FOUND, orderId);
        }
        if (!order.getUser().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, "You can not access this order's payment."));
        }
        return order;
    }

    private static BaseException error(MessageType type, Long orderId) {
        return new BaseException(new ErrorMessage(type, orderId.toString()));
    }

    // ── starting a payment ───────────────────────────────────────────────────

    /** @param open the payment attempt that may still be payable, or null */
    private record Preparation(PaymentStart start, Payment open) {
    }

    @Override
    public List<PaymentProvider> findMethods() {
        return gateways.available();
    }

    @Override
    public DtoPayment createPayment(DtoPaymentRequest request, Long userId) {
        PaymentProvider provider = request.getProvider() != null ? request.getProvider() : PaymentProvider.STRIPE;
        if (!gateways.available().contains(provider)) {
            throw new BaseException(new ErrorMessage(MessageType.PAYMENT_METHOD_NOT_AVAILABLE, provider.name()));
        }
        Preparation prepared = prepare(request.getOrderId(), userId, PaymentStart.Mode.WEB_PAGE);
        if (isFree(prepared)) {
            return completeFree(prepared.start());
        }
        closeOpenAttempt(prepared);
        Opened opened = open(prepared.start(), request.getPaymentMethod(), provider);
        opened.payment().setRedirectUrl(opened.started().redirectUrl());
        return opened.payment();
    }

    private static boolean isFree(Preparation prepared) {
        return prepared.start().amount().signum() == 0;
    }

    /** A coupon covered everything; providers refuse to charge 0. */
    private DtoPayment completeFree(PaymentStart start) {
        return transaction.execute(status -> {
            save(start, PaymentMethod.CREDIT_CARD, PaymentProvider.STRIPE, new StartedPayment("free-" + start.orderId(), null, null, null));
            paymentCompletion.completePayment(start.orderId(),
                    new PaidInfo(PaymentProvider.STRIPE, null, null, start.amount(), start.currency()));
            return paymentMapper.toDto(paymentRepository.findByOrderId(start.orderId()).orElseThrow());
        });
    }

    @Override
    public DtoPaymentIntentResponse createPaymentIntent(Long orderId, Long userId) {
        Preparation prepared = prepare(orderId, userId, PaymentStart.Mode.MOBILE_SHEET);
        if (isFree(prepared)) {
            completeFree(prepared.start());
            throw error(MessageType.PAYMENT_ALREADY_COMPLETED, orderId); // nothing to show a payment sheet for
        }
        ProviderPayment reusable = closeOpenAttempt(prepared);
        if (reusable != null) {
            return new DtoPaymentIntentResponse(reusable.clientSecret(), reusable.providerRef());
        }
        StartedPayment started = open(prepared.start(), PaymentMethod.CREDIT_CARD, PaymentProvider.STRIPE).started();
        return new DtoPaymentIntentResponse(started.clientSecret(), started.providerRef());
    }

    private Preparation prepare(Long orderId, Long userId, PaymentStart.Mode mode) {
        return transaction.execute(status -> {
            Order order = getOwnedOrder(orderId, userId);
            Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);
            requirePayable(order, payment);
            return new Preparation(
                    new PaymentStart(orderId, order.getGrandTotal(), CURRENCY, buyerOf(order), mode,
                            returnUrl("success", orderId), returnUrl("cancel", orderId)),
                    payment != null && payment.getStatus() == PaymentStatus.PENDING ? payment : null);
        });
    }

    private static PaymentStart.Buyer buyerOf(Order order) {
        User user = order.getUser();
        Address address = order.getAddress();
        return new PaymentStart.Buyer(user.getId(), user.getFirstName(), user.getLastName(), user.getEmail(),
                address.getFullAddress() + " " + address.getDistrict(), address.getCity());
    }

    private String returnUrl(String result, Long orderId) {
        return frontendBaseUrl + "/individual/orders?payment=" + result + "&orderId=" + orderId;
    }

    private static void requirePayable(Order order, Payment payment) {
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw error(MessageType.ORDER_ALREADY_CANCELLED, order.getId());
        }
        boolean paid = payment != null && payment.getStatus() != PaymentStatus.PENDING
                && payment.getStatus() != PaymentStatus.FAILED;
        if (paid || order.getStatus() != OrderStatus.PENDING) {
            throw error(MessageType.PAYMENT_ALREADY_COMPLETED, order.getId());
        }
    }

    /**
     * One open attempt per order, otherwise the buyer could pay twice (web page, then mobile). Returns the
     * open attempt itself when the mobile app can simply continue it.
     */
    private ProviderPayment closeOpenAttempt(Preparation prepared) {
        Payment open = prepared.open();
        if (open == null) {
            return null;
        }
        ProviderPayment found = paymentReconciler.check(open);
        if (prepared.start().mode() == PaymentStart.Mode.MOBILE_SHEET
                && found.status() == ProviderPayment.Status.OPEN && found.clientSecret() != null) {
            return found;
        }
        if (!paymentReconciler.closeIfUnpaid(open, found)) {
            throw error(MessageType.PAYMENT_ALREADY_COMPLETED, prepared.start().orderId());
        }
        return null;
    }

    private record Opened(StartedPayment started, DtoPayment payment) {
    }

    private Opened open(PaymentStart start, PaymentMethod method, PaymentProvider provider) {
        StartedPayment started = gateways.get(provider).start(start);
        if (started.payableFor() != null) { // remembered before the buyer can see the page
            paymentPages.save(new PaymentPage(start.orderId(), provider, started.providerRef(),
                    LocalDateTime.now().plus(started.payableFor())));
        }
        try {
            return new Opened(started, transaction.execute(status -> save(start, method, provider, started)));
        } catch (RuntimeException e) {
            // Cancelled or paid while the provider was answering: leave no payable page behind.
            try {
                gateways.get(provider).close(started.providerRef());
            } catch (PaymentProviderException notClosed) {
                log.warn("[Payment] Could not close the unused attempt of order {}: {}", start.orderId(), notClosed.getMessage());
            }
            throw e;
        }
    }

    private DtoPayment save(PaymentStart start, PaymentMethod method, PaymentProvider provider, StartedPayment started) {
        Order order = orderService.lockMasterOrder(start.orderId());
        Payment payment = paymentRecords.findCurrent(start.orderId()).orElseGet(Payment::new);
        requirePayable(order, payment.getId() == null ? null : payment);

        LocalDateTime now = LocalDateTime.now();
        if (payment.getCreatedAt() == null) {
            payment.setCreatedAt(now);
        }
        payment.setUpdatedAt(now);
        payment.setOrder(order);
        payment.setAmount(start.amount());
        payment.setPaymentMethod(method != null ? method : PaymentMethod.CREDIT_CARD);
        payment.setProvider(provider);
        payment.setTransactionKey(started.providerRef());
        payment.setStatus(PaymentStatus.PENDING);
        return paymentMapper.toDto(paymentRepository.save(payment));
    }

    // ── webhook ──────────────────────────────────────────────────────────────

    @Override
    public void handleWebhook(PaymentProvider provider, String body, Map<String, String> headers) {
        ProviderNotification notification = gateways.get(provider).parseWebhook(body, headers);
        switch (notification.type()) {
            case PAID -> paymentCompletion.completePayment(notification.orderId(), notification.payment().toPaidInfo(provider));
            case EXPIRED -> transaction.executeWithoutResult(status -> expire(notification));
            case LOOK -> paymentReconciler.checkPage(provider, notification.payment().providerRef());
            case IGNORED -> { /* nothing for us */ }
        }
    }

    /** Only the current attempt can fail the payment; an older page that runs out later means nothing. */
    private void expire(ProviderNotification notification) {
        Order order = orderService.lockMasterOrder(notification.orderId());
        paymentRecords.findCurrent(order.getId())
                .filter(payment -> payment.getStatus() == PaymentStatus.PENDING)
                .filter(payment -> payment.getTransactionKey().equals(notification.payment().providerRef()))
                .ifPresent(payment -> {
                    payment.setStatus(PaymentStatus.FAILED);
                    paymentRepository.save(payment);
                });
    }

    @Override
    public String finishPage(PaymentProvider provider, String providerRef) {
        Optional<PaymentPage> page = paymentPages.findByProviderAndProviderRef(provider, providerRef);
        if (page.isEmpty()) {
            return frontendBaseUrl + "/individual/orders";
        }
        Long orderId = page.get().getOrderId();
        try {
            paymentReconciler.checkPage(provider, providerRef);
        } catch (PaymentProviderException e) {
            log.warn("[Payment] Could not ask {} about order {}, the job will: {}", provider, orderId, e.getMessage());
            return returnUrl("pending", orderId);
        }
        boolean paid = paymentRepository.findByOrderId(orderId)
                .filter(payment -> payment.getStatus() == PaymentStatus.SUCCESS).isPresent();
        return returnUrl(paid ? "success" : "cancel", orderId);
    }

    // ── reading ──────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public DtoPayment findPaymentByOrderId(Long orderId, Long userId) {
        getOwnedOrder(orderId, userId);
        return paymentRepository.findByOrderId(orderId).map(paymentMapper::toDto)
                .orElseThrow(() -> error(MessageType.NO_PAYMENT_FOUND_FOR_THIS_ORDER, orderId));
    }

    @Override
    @Transactional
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
    @Transactional
    public boolean hasSuccessfulPayment(Long orderId, Long userId) {
        getOwnedOrder(orderId, userId);
        return paymentRepository.findByOrderId(orderId).stream()
                .anyMatch(p -> p.getStatus() == PaymentStatus.SUCCESS);
    }

    @Override
    @Transactional
    public void deleteForUser(Long userId) {
        paymentRepository.deleteAllByUserId(userId);
    }
}
