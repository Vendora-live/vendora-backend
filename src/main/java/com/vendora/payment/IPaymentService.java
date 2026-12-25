package com.vendora.payment;

import com.vendora.payment.dto.DtoPaymentRequest;
import com.vendora.payment.dto.DtoPayment;
import com.vendora.payment.dto.DtoPaymentIntentResponse;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

import java.util.Map;

public interface IPaymentService {

    DtoPayment createPayment(DtoPaymentRequest request, Long userId);

    DtoPayment findPaymentByOrderId(Long orderId, Long userId);

    RestPageableEntity<DtoPayment> findPaymentsByUserId(Long userId, Long callerId, RestPageableRequest request);

    boolean hasSuccessfulPayment(Long orderId, Long userId);

    void handleWebhook(PaymentProvider provider, String body, Map<String, String> headers);

    DtoPaymentIntentResponse createPaymentIntent(Long orderId, Long userId);

    void deleteForUser(Long userId);
}
