package com.vendora.payment.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.payment.dto.DtoPaymentRequest;
import com.vendora.payment.dto.DtoPayment;
import com.vendora.payment.dto.DtoPaymentIntentResponse;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.payment.IPaymentService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class RestPaymentControllerImpl extends RestBaseController implements IRestPaymentController {

    private final IPaymentService paymentService;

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

    @PutMapping("/order/{orderId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<DtoPayment> updatePaymentStatus(
            @PathVariable Long orderId,
            @RequestParam PaymentStatus newStatus,
            @RequestParam(required = false) String transactionKey) {
        return ok(paymentService.updatePaymentStatus(orderId, newStatus, transactionKey, null));
    }

    @PostMapping("/webhook")
    @Override
    public RootEntity<Void> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader("Stripe-Signature") String sigHeader) {
        paymentService.handleStripeWebhook(payload, sigHeader);
        return ok();
    }

    @PostMapping("/payment-intent")
    @Override
    public RootEntity<DtoPaymentIntentResponse> createPaymentIntent(@RequestParam Long orderId, @AuthenticationPrincipal UserDetails userDetails) {
        return ok(paymentService.createPaymentIntent(orderId, getUserIdByToken(userDetails)));
    }
}
