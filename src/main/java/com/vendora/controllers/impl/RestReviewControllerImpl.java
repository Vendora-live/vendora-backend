package com.vendora.controllers.impl;

import com.vendora.controllers.IRestReviewController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoReviewRequest;
import com.vendora.dto.response.DtoReview;
import com.vendora.entities.User;
import com.vendora.enums.RoleType;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.services.IReviewService;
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
@RequestMapping("/api/reviews")
@RequiredArgsConstructor
public class RestReviewControllerImpl extends RestBaseController implements IRestReviewController {

    private final IReviewService reviewService;

    @PostMapping()
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoReview> createReview(@Valid @RequestBody DtoReviewRequest request, @AuthenticationPrincipal UserDetails userDetails) {
        return ok(reviewService.createReview(request, getUserIdByToken(userDetails)));
    }

    @GetMapping("/product/{productId}")
    @Override
    public RootEntity<RestPageableEntity<DtoReview>> getProductReviews(@PathVariable Long productId, @ModelAttribute RestPageableRequest request) {
        return ok(reviewService.findProductReviews(productId, request));
    }

    @GetMapping()
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<RestPageableEntity<DtoReview>> findAllReviews(@ModelAttribute RestPageableRequest request) {
        return ok(reviewService.findAllReviews(request));
    }

    @GetMapping("/{id}")
    @Override
    public RootEntity<DtoReview> findReviewById(@PathVariable Long id) {
        return ok(reviewService.findReviewById(id));
    }

    @GetMapping("/{userId}/reviews")
    @Override
    public RootEntity<RestPageableEntity<DtoReview>> findReviewsByUser(@PathVariable Long userId, @AuthenticationPrincipal UserDetails userDetails, @ModelAttribute RestPageableRequest request) {
        User caller = (User) userDetails;
        if (!caller.getId().equals(userId) && caller.getRoleType() != RoleType.ADMIN) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, null));
        }
        return ok(reviewService.findReviewsByUser(userId, request));
    }

    @GetMapping("/my-reviews")
    @Override
    public RootEntity<RestPageableEntity<DtoReview>> findMyReviews(@AuthenticationPrincipal UserDetails userDetails, @ModelAttribute RestPageableRequest request) {
        return ok(reviewService.findReviewsByUser(getUserIdByToken(userDetails), request));
    }

    @GetMapping("/corporate/{storeId}/my-reviews")
    @Override
    public RootEntity<RestPageableEntity<DtoReview>> findReviewsByStoreId(@PathVariable Long storeId, @AuthenticationPrincipal UserDetails userDetails, @ModelAttribute RestPageableRequest request) {
        return ok(reviewService.findReviewByStoreId(storeId, getUserIdByToken(userDetails), request));
    }

    @PutMapping("/{reviewId}")
    @Override
    public RootEntity<DtoReview> updateReview(@PathVariable Long reviewId, @Valid @RequestBody DtoReviewRequest request, @AuthenticationPrincipal UserDetails userDetails) {
        return ok(reviewService.updateReview(reviewId, request, getUserIdByToken(userDetails)));
    }

    @DeleteMapping("/my-reviews/{reviewId}")
    @Override
    public RootEntity<Void> deleteMyReview(@PathVariable Long reviewId, @AuthenticationPrincipal UserDetails userDetails) {
        reviewService.deleteMyReview(reviewId, getUserIdByToken(userDetails));
        return ok();
    }

    @DeleteMapping("/{reviewId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<Void> deleteReview(@PathVariable Long reviewId) {
        reviewService.deleteReview(reviewId);
        return ok();
    }

}
