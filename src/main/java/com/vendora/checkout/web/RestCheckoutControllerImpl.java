package com.vendora.checkout.web;

import com.vendora.checkout.CheckoutFacade;
import com.vendora.order.dto.DtoOrder;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.shared.utils.RootEntity;
import com.vendora.shared.web.RestBaseController;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class RestCheckoutControllerImpl extends RestBaseController implements IRestCheckoutController {

    private final CheckoutFacade checkoutFacade;

    @PostMapping("/create")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoOrder> createOrder(@AuthenticationPrincipal UserDetails userDetails, @Valid @RequestBody DtoOrderRequest request) {
        return ok(checkoutFacade.placeOrder(getUserIdByToken(userDetails), request));
    }

    @PutMapping("/{orderId}/cancel")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<Void> cancelOrder(@PathVariable Long orderId, @AuthenticationPrincipal UserDetails userDetails) {
        checkoutFacade.cancelByBuyer(orderId, getUserIdByToken(userDetails));
        return ok();
    }
}
