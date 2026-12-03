package com.vendora.controllers.impl;

import com.vendora.controllers.IRestStoreReviewController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoStoreReviewRequest;
import com.vendora.dto.response.DtoStoreReview;
import com.vendora.dto.response.DtoStoreScore;
import com.vendora.services.IStoreReviewService;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/store-reviews")
@RequiredArgsConstructor
public class RestStoreReviewControllerImpl extends RestBaseController implements IRestStoreReviewController {

    private final IStoreReviewService storeReviewService;

    @PostMapping
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoStoreReview> createStoreReview(
            @Valid @RequestBody DtoStoreReviewRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(storeReviewService.createStoreReview(request, getUserIdByToken(userDetails)));
    }

    @GetMapping("/store/{storeId}")
    @Override
    public RootEntity<RestPageableEntity<DtoStoreReview>> getStoreReviews(
            @PathVariable Long storeId,
            @ModelAttribute RestPageableRequest request) {
        return ok(storeReviewService.getStoreReviews(storeId, request));
    }

    @GetMapping("/store/{storeId}/score")
    @Override
    public RootEntity<DtoStoreScore> getStoreScore(@PathVariable Long storeId) {
        return ok(storeReviewService.getStoreScore(storeId));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<RestPageableEntity<DtoStoreReview>> getMyStoreReviews(
            @AuthenticationPrincipal UserDetails userDetails,
            @ModelAttribute RestPageableRequest request) {
        return ok(storeReviewService.getMyStoreReviews(getUserIdByToken(userDetails), request));
    }
}
