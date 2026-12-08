package com.vendora.controllers.impl;

import com.vendora.controllers.IRestPaymentController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoPaymentRequest;
import com.vendora.dto.response.DtoPayment;
import com.vendora.dto.response.DtoPaymentIntentResponse;
import com.vendora.enums.PaymentStatus;
import com.vendora.services.IPaymentService;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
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
