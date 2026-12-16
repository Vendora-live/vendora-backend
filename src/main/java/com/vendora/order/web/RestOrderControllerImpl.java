package com.vendora.order.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.order.dto.DtoOrder;
import com.vendora.order.IOrderService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class RestOrderControllerImpl extends RestBaseController implements IRestOrderController {

    private final IOrderService orderService;

    @PostMapping("/create")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoOrder> createOrder(@AuthenticationPrincipal UserDetails userDetails, @Valid @RequestBody DtoOrderRequest request) {
        return ok(orderService.createOrder(getUserIdByToken(userDetails), request));
    }

    @GetMapping("/my-orders")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<RestPageableEntity<DtoOrder>> findMyOrders(@AuthenticationPrincipal UserDetails userDetails, @ModelAttribute RestPageableRequest request) {
        return ok(orderService.findMyOrders(getUserIdByToken(userDetails), request));
    }

    @GetMapping("/{orderId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'INDIVIDUAL', 'CORPORATE')")
    @Override
    public RootEntity<DtoOrder> findOrderById(@PathVariable Long orderId, @AuthenticationPrincipal UserDetails userDetails) {
        boolean isAdmin = userDetails.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return ok(orderService.findOrderById(orderId, getUserIdByToken(userDetails), isAdmin));
    }

    @PutMapping("/{orderId}/cancel")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<Void> cancelOrder(@PathVariable Long orderId, @AuthenticationPrincipal UserDetails userDetails) {
        orderService.cancelOrder(orderId, getUserIdByToken(userDetails));
        return ok();
    }

    @GetMapping("/store/{storeId}")
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public RootEntity<RestPageableEntity<DtoOrder>> findOrdersByStoreId(@PathVariable Long storeId, @AuthenticationPrincipal UserDetails userDetails, @ModelAttribute RestPageableRequest request) {
        return ok(orderService.findOrdersByStoreId(storeId, getUserIdByToken(userDetails), request));
    }

    @GetMapping("/admin/all")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<RestPageableEntity<DtoOrder>> findAllOrders(@ModelAttribute RestPageableRequest request) {
        return ok(orderService.findAllOrders(request));
    }

}
