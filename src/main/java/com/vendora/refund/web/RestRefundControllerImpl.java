package com.vendora.refund.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.refund.dto.DtoRefundRequest;
import com.vendora.refund.dto.DtoRejectRefundRequest;
import com.vendora.refund.dto.DtoRefundResponse;
import com.vendora.refund.IRefundService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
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
        return ok(refundService.approveRefund(refundId, storeId, getUserIdByToken(userDetails)));
    }

    @PatchMapping("/{refundId}/reject")
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public RootEntity<DtoRefundResponse> rejectRefund(
            @PathVariable Long refundId,
            @RequestParam Long storeId,
            @RequestBody DtoRejectRefundRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(refundService.rejectRefund(refundId, request, storeId, getUserIdByToken(userDetails)));
    }

    @GetMapping("/admin/all")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<RestPageableEntity<DtoRefundResponse>> getAllRefundRequests(
            @ModelAttribute RestPageableRequest request) {
        return ok(refundService.getAllRefundRequests(request));
    }

}
