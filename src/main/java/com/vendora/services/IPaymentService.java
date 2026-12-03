package com.vendora.services;

import com.vendora.dto.request.DtoPaymentRequest;
import com.vendora.dto.response.DtoPayment;
import com.vendora.dto.response.DtoPaymentIntentResponse;
import com.vendora.enums.PaymentStatus;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface IPaymentService {

    DtoPayment createPayment(DtoPaymentRequest request);

    DtoPayment findPaymentByOrderId(Long orderId);

    RestPageableEntity<DtoPayment> findPaymentsByUserId(Long userId, RestPageableRequest request);

    boolean hasSuccessfulPayment(Long orderId);

    DtoPayment updatePaymentStatus(Long orderId, PaymentStatus newStatus, String transactionKey, String paymentIntentId);

    void handleStripeWebhook(String payload, String sigHeader);

    DtoPaymentIntentResponse createPaymentIntent(Long orderId);
}
