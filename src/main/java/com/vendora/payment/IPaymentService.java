package com.vendora.payment;

import com.vendora.payment.dto.DtoPaymentRequest;
import com.vendora.payment.dto.DtoPayment;
import com.vendora.payment.dto.DtoPaymentIntentResponse;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

import java.util.List;
import java.util.Map;

public interface IPaymentService {

    /** The providers a buyer can choose from. */
    List<PaymentProvider> findMethods();

    DtoPayment createPayment(DtoPaymentRequest request, Long userId);

    DtoPayment findPaymentByOrderId(Long orderId, Long userId);

    RestPageableEntity<DtoPayment> findPaymentsByUserId(Long userId, Long callerId, RestPageableRequest request);

    boolean hasSuccessfulPayment(Long orderId, Long userId);

    void handleWebhook(PaymentProvider provider, String body, Map<String, String> headers);

    /** The buyer came back from a payment page. Asks the provider what happened; returns the web address to show next. */
    String finishPage(PaymentProvider provider, String providerRef);

    DtoPaymentIntentResponse createPaymentIntent(Long orderId, Long userId);

    void deleteForUser(Long userId);
}
