package com.vendora.insight.internal;

import com.vendora.account.IUserService;
import com.vendora.account.domain.RoleType;
import com.vendora.account.dto.DtoUser;
import com.vendora.cart.ICartService;
import com.vendora.insight.IAuditLogService;
import com.vendora.insight.IUserDeletionService;
import com.vendora.order.IOrderService;
import com.vendora.payment.IPaymentService;
import com.vendora.review.IReviewService;
import com.vendora.shared.AuthenticatedUser;
import com.vendora.shipping.IShipmentService;
import com.vendora.store.IStoreService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/** Deletes a user and everything the user owns, module by module, in one transaction. */
@Service
@RequiredArgsConstructor
public class UserDeletionServiceImpl implements IUserDeletionService {

    private final IUserService userService;
    private final IAuditLogService auditLogService;
    private final IReviewService reviewService;
    private final IPaymentService paymentService;
    private final IShipmentService shipmentService;
    private final IOrderService orderService;
    private final ICartService cartService;
    private final IStoreService storeService;

    private Long currentAdminId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof AuthenticatedUser u) return u.getId();
        return null;
    }

    @Override
    @Transactional
    public void deleteUser(Long id) {
        DtoUser user = userService.findUserById(id);

        Long adminId = currentAdminId();
        if (adminId != null) {
            auditLogService.logAction(adminId, RoleType.ADMIN, "USER_DELETED",
                    "Deleted user id=" + id + " email=" + user.getEmail());
        }

        // Reviews
        reviewService.deleteForUser(id);

        // Payments & Shipments (reference orders, so they go before orders)
        paymentService.deleteForUser(id);
        shipmentService.deleteForUser(id);

        // Order items -> sub-orders -> parent orders
        orderService.deleteForUser(id);

        // Cart and store (and the corporate requests) reference the user row, so they go before it
        cartService.deleteForUser(id);
        storeService.deleteForUser(id);

        // Tokens, addresses (after orders, which hold the address FK) and the user itself (cascades the profile)
        userService.deleteForUser(id);
    }
}
