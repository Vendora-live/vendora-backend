package com.vendora.services;

import com.vendora.dto.request.DtoPaymentRequest;
import com.vendora.dto.response.DtoPayment;
import com.vendora.enums.PaymentStatus;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.stripe.exception.StripeException;

public interface IPaymentService {

    DtoPayment createPayment(DtoPaymentRequest request);

    DtoPayment findPaymentByOrderId(Long orderId);

    RestPageableEntity<DtoPayment> findPaymentsByUserId(Long userId, RestPageableRequest request);

    boolean hasSuccessfulPayment(Long orderId);

    DtoPayment updatePaymentStatus(Long orderId, PaymentStatus newStatus, String transactionKey);

    DtoPayment refundPaymentItem(Long orderId, Long orderItemId) throws StripeException;

    void handleStripeWebhook(String payload, String sigHeader);
}
