package com.vendora.review.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.review.dto.DtoStoreReviewRequest;
import com.vendora.review.dto.DtoStoreReview;
import com.vendora.review.dto.DtoStoreScore;
import com.vendora.review.IStoreReviewService;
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
