package com.vendora.payment;

import com.vendora.payment.dto.DtoPaymentRequest;
import com.vendora.payment.dto.DtoPayment;
import com.vendora.payment.dto.DtoPaymentIntentResponse;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface IPaymentService {

    DtoPayment createPayment(DtoPaymentRequest request, Long userId);

    DtoPayment findPaymentByOrderId(Long orderId, Long userId);

    RestPageableEntity<DtoPayment> findPaymentsByUserId(Long userId, Long callerId, RestPageableRequest request);

    boolean hasSuccessfulPayment(Long orderId, Long userId);

    DtoPayment updatePaymentStatus(Long orderId, PaymentStatus newStatus, String transactionKey, String paymentIntentId);

    void handleStripeWebhook(String payload, String sigHeader);

    DtoPaymentIntentResponse createPaymentIntent(Long orderId, Long userId);

    void deleteForUser(Long userId);
}
