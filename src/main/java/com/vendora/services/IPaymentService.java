package com.vendora.services;

import com.vendora.dto.request.DtoPaymentRequest;
import com.vendora.dto.response.DtoPayment;
import com.vendora.dto.response.DtoPaymentIntentResponse;
import com.vendora.enums.PaymentStatus;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface IPaymentService {

    DtoPayment createPayment(DtoPaymentRequest request, Long userId);

    DtoPayment findPaymentByOrderId(Long orderId, Long userId);

    RestPageableEntity<DtoPayment> findPaymentsByUserId(Long userId, Long callerId, RestPageableRequest request);

    boolean hasSuccessfulPayment(Long orderId, Long userId);

    DtoPayment updatePaymentStatus(Long orderId, PaymentStatus newStatus, String transactionKey, String paymentIntentId);

    void handleStripeWebhook(String payload, String sigHeader);

    DtoPaymentIntentResponse createPaymentIntent(Long orderId, Long userId);
}
