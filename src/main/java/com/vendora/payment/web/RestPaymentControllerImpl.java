package com.vendora.payment.web;

import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import java.net.URI;
import java.util.List;
import com.vendora.shared.web.RestBaseController;
import com.vendora.payment.dto.DtoPaymentRequest;
import com.vendora.payment.dto.DtoPayment;
import com.vendora.payment.dto.DtoPaymentIntentResponse;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.IPaymentService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.TreeMap;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class RestPaymentControllerImpl extends RestBaseController implements IRestPaymentController {

    private final IPaymentService paymentService;

    @GetMapping("/methods")
    @Override
    public RootEntity<List<PaymentProvider>> findMethods() {
        return ok(paymentService.findMethods());
    }

    @PostMapping("/create")
    @Override
    public RootEntity<DtoPayment> createPayment(@RequestBody DtoPaymentRequest request, @AuthenticationPrincipal UserDetails userDetails) {
        return ok(paymentService.createPayment(request, getUserIdByToken(userDetails)));
    }

    @GetMapping("/order/{orderId}")
    @Override
    public RootEntity<DtoPayment> findPaymentByOrderId(@PathVariable Long orderId, @AuthenticationPrincipal UserDetails userDetails) {
        return ok(paymentService.findPaymentByOrderId(orderId, getUserIdByToken(userDetails)));
    }

    @GetMapping("/user/{userId}")
    @Override
    public RootEntity<RestPageableEntity<DtoPayment>> findPaymentsByUserId(@PathVariable Long userId, @AuthenticationPrincipal UserDetails userDetails, @ModelAttribute RestPageableRequest request) {
        return ok(paymentService.findPaymentsByUserId(userId, getUserIdByToken(userDetails), request));
    }

    @GetMapping("/order/{orderId}/is-successful")
    @Override
    public RootEntity<Boolean> hasSuccessfulPayment(@PathVariable Long orderId, @AuthenticationPrincipal UserDetails userDetails) {
        return ok(paymentService.hasSuccessfulPayment(orderId, getUserIdByToken(userDetails)));
    }

    @PostMapping("/webhook")
    @Override
    public RootEntity<Void> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader HttpHeaders headers) {
        return handleWebhook(PaymentProvider.STRIPE, payload, headers);
    }

    @PostMapping("/iyzico/webhook")
    @Override
    public RootEntity<Void> handleIyzicoWebhook(@RequestBody String payload, @RequestHeader HttpHeaders headers) {
        return handleWebhook(PaymentProvider.IYZICO, payload, headers);
    }

    private RootEntity<Void> handleWebhook(PaymentProvider provider, String payload, HttpHeaders headers) {
        Map<String, String> anyCase = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        anyCase.putAll(headers.toSingleValueMap());
        paymentService.handleWebhook(provider, payload, anyCase);
        return ok();
    }

    /** iyzico sends the buyer's browser here with a form POST; 303 turns it into a normal page view. */
    @PostMapping("/iyzico/callback")
    @Override
    public ResponseEntity<Void> returnFromIyzico(@RequestParam(defaultValue = "") String token) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .location(URI.create(paymentService.finishPage(PaymentProvider.IYZICO, token))).build();
    }

    @PostMapping("/payment-intent")
    @Override
    public RootEntity<DtoPaymentIntentResponse> createPaymentIntent(@RequestParam Long orderId, @AuthenticationPrincipal UserDetails userDetails) {
        return ok(paymentService.createPaymentIntent(orderId, getUserIdByToken(userDetails)));
    }
}
