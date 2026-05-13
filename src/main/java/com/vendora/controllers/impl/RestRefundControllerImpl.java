package com.vendora.controllers.impl;

import com.vendora.controllers.IRestRefundController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoRefundRequest;
import com.vendora.dto.request.DtoRejectRefundRequest;
import com.vendora.dto.response.DtoRefundResponse;
import com.vendora.entities.User;
import com.vendora.services.IRefundService;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/refunds")
@RequiredArgsConstructor
public class RestRefundControllerImpl extends RestBaseController implements IRestRefundController {

    private final IRefundService refundService;

    @PostMapping
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoRefundResponse> createRefundRequest(
            @RequestBody DtoRefundRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(refundService.createRefundRequest(request, getUserIdByToken(userDetails)));
    }

    @GetMapping("/my-requests")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<RestPageableEntity<DtoRefundResponse>> getMyRefundRequests(
            @AuthenticationPrincipal UserDetails userDetails,
            @ModelAttribute RestPageableRequest request) {
        return ok(refundService.getMyRefundRequests(getUserIdByToken(userDetails), request));
    }

    @GetMapping("/store/{storeId}")
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public RootEntity<RestPageableEntity<DtoRefundResponse>> getStoreRefundRequests(
            @PathVariable Long storeId,
            @AuthenticationPrincipal UserDetails userDetails,
            @ModelAttribute RestPageableRequest request) {
        return ok(refundService.getRefundRequestsByStore(storeId, getUserIdByToken(userDetails), request));
    }

    @PatchMapping("/{refundId}/approve")
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public RootEntity<DtoRefundResponse> approveRefund(
            @PathVariable Long refundId,
            @RequestParam Long storeId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(refundService.approveRefund(refundId, storeId));
    }

    @PatchMapping("/{refundId}/reject")
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public RootEntity<DtoRefundResponse> rejectRefund(
            @PathVariable Long refundId,
            @RequestParam Long storeId,
            @RequestBody DtoRejectRefundRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(refundService.rejectRefund(refundId, request, storeId));
    }

    @GetMapping("/admin/all")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<RestPageableEntity<DtoRefundResponse>> getAllRefundRequests(
            @ModelAttribute RestPageableRequest request) {
        return ok(refundService.getAllRefundRequests(request));
    }

    private Long getUserIdByToken(UserDetails userDetails) {
        return ((User) userDetails).getId();
    }
}
