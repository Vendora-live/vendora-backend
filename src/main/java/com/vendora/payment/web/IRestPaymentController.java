package com.vendora.payment.web;

import com.vendora.payment.domain.PaymentProvider;
import org.springframework.http.ResponseEntity;
import java.util.List;
import com.vendora.payment.dto.DtoPaymentRequest;
import com.vendora.payment.dto.DtoPayment;
import com.vendora.payment.dto.DtoPaymentIntentResponse;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestPaymentController {

    RootEntity<List<PaymentProvider>> findMethods();

    RootEntity<DtoPayment> createPayment(DtoPaymentRequest request, UserDetails userDetails);

    RootEntity<DtoPayment> findPaymentByOrderId(Long orderId, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoPayment>> findPaymentsByUserId(Long userId, UserDetails userDetails, RestPageableRequest request);

    RootEntity<Boolean> hasSuccessfulPayment(Long orderId, UserDetails userDetails);

    RootEntity<Void> handleStripeWebhook(String payload, HttpHeaders headers);

    RootEntity<Void> handleIyzicoWebhook(String payload, HttpHeaders headers);

    ResponseEntity<Void> returnFromIyzico(String token);

    RootEntity<DtoPaymentIntentResponse> createPaymentIntent(Long orderId, UserDetails userDetails);
}
