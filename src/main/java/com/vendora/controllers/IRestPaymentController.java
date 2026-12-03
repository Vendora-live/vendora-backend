package com.vendora.controllers;

import com.vendora.dto.request.DtoPaymentRequest;
import com.vendora.dto.response.DtoPayment;
import com.vendora.dto.response.DtoPaymentIntentResponse;
import com.vendora.enums.PaymentStatus;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
public interface IRestPaymentController {

    RootEntity<DtoPayment> createPayment(DtoPaymentRequest request);

    RootEntity<DtoPayment> findPaymentByOrderId(Long orderId);

    RootEntity<RestPageableEntity<DtoPayment>> findPaymentsByUserId(Long userId, RestPageableRequest request);

    RootEntity<Boolean> hasSuccessfulPayment(Long orderId);

    RootEntity<DtoPayment> updatePaymentStatus(Long orderId, PaymentStatus newStatus, String transactionKey);

    RootEntity<Void> handleStripeWebhook(String payload, String sigHeader);

    RootEntity<DtoPaymentIntentResponse> createPaymentIntent(Long orderId);
}
