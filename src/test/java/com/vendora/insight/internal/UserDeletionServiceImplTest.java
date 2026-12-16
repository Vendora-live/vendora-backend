package com.vendora.insight.internal;

import com.vendora.account.IUserService;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.account.dto.DtoUser;
import com.vendora.cart.ICartService;
import com.vendora.insight.IAuditLogService;
import com.vendora.order.IOrderService;
import com.vendora.payment.IPaymentService;
import com.vendora.review.IReviewService;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.shipping.IShipmentService;
import com.vendora.store.IStoreService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class UserDeletionServiceImplTest {

    private IUserService userService;
    private IAuditLogService auditLogService;
    private IReviewService reviewService;
    private IPaymentService paymentService;
    private IShipmentService shipmentService;
    private IOrderService orderService;
    private ICartService cartService;
    private IStoreService storeService;
    private UserDeletionServiceImpl deletion;

    @BeforeEach
    void setUp() {
        userService = mock(IUserService.class);
        auditLogService = mock(IAuditLogService.class);
        reviewService = mock(IReviewService.class);
        paymentService = mock(IPaymentService.class);
        shipmentService = mock(IShipmentService.class);
        orderService = mock(IOrderService.class);
        cartService = mock(ICartService.class);
        storeService = mock(IStoreService.class);
        deletion = new UserDeletionServiceImpl(userService, auditLogService, reviewService, paymentService,
                shipmentService, orderService, cartService, storeService);
        DtoUser target = new DtoUser();
        target.setEmail("t@test.com");
        when(userService.findUserById(9L)).thenReturn(target);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void signInAs(User principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private User admin() {
        User admin = new User();
        admin.setId(1L);
        admin.setRoleType(RoleType.ADMIN);
        return admin;
    }

    @Test
    void removes_what_the_user_owns_in_the_order_the_foreign_keys_need() {
        signInAs(admin());

        deletion.deleteUser(9L);

        InOrder order = inOrder(userService, auditLogService, reviewService, paymentService, shipmentService,
                orderService, cartService, storeService);
        order.verify(userService).findUserById(9L);
        order.verify(auditLogService).logAction(1L, RoleType.ADMIN, "USER_DELETED", "Deleted user id=9 email=t@test.com");
        order.verify(reviewService).deleteForUser(9L);
        order.verify(paymentService).deleteForUser(9L);
        order.verify(shipmentService).deleteForUser(9L);
        order.verify(orderService).deleteForUser(9L);
        order.verify(cartService).deleteForUser(9L);
        order.verify(storeService).deleteForUser(9L);
        order.verify(userService).deleteForUser(9L);
    }

    @Test
    void an_unknown_user_stops_everything_before_any_deletion() {
        when(userService.findUserById(404L))
                .thenThrow(new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, "404")));

        assertThrows(BaseException.class, () -> deletion.deleteUser(404L));

        verifyNoInteractions(auditLogService, reviewService, paymentService, shipmentService, orderService,
                cartService, storeService);
        verify(userService, never()).deleteForUser(anyLong());
    }

    @Test
    void without_a_user_principal_nothing_is_audited_but_the_user_is_still_deleted() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymous", null, java.util.List.of()));

        deletion.deleteUser(9L);

        verify(auditLogService, never()).logAction(any(), any(), anyString(), anyString());
        verify(userService).deleteForUser(9L);
    }

    @Test
    void a_failure_in_one_module_stops_the_rest() {
        signInAs(admin());
        doThrow(new IllegalStateException("fk")).when(shipmentService).deleteForUser(9L);

        assertThrows(IllegalStateException.class, () -> deletion.deleteUser(9L));

        verify(orderService, never()).deleteForUser(anyLong());
        verify(userService, never()).deleteForUser(anyLong());
    }
}
