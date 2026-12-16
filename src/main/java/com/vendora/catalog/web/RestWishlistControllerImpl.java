package com.vendora.catalog.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.catalog.dto.DtoAddToWishlistRequest;
import com.vendora.catalog.dto.DtoWishlistResponse;
import com.vendora.catalog.IWishlistService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/wishlists")
@RequiredArgsConstructor
public class RestWishlistControllerImpl extends RestBaseController implements IRestWishlistController {

    private final IWishlistService wishlistService;

    @PostMapping
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoWishlistResponse> addToWishlist(
            @Valid @RequestBody DtoAddToWishlistRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(wishlistService.addToWishlist(getUserIdByToken(userDetails), request.getProductId()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<Void> removeFromWishlist(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        wishlistService.removeFromWishlist(getUserIdByToken(userDetails), id);
        return ok();
    }

    @DeleteMapping("/by-product/{productId}")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<Void> removeFromWishlistByProductId(
            @PathVariable Long productId,
            @AuthenticationPrincipal UserDetails userDetails) {
        wishlistService.removeFromWishlistByProductId(getUserIdByToken(userDetails), productId);
        return ok();
    }

    @GetMapping("/my-items")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<RestPageableEntity<DtoWishlistResponse>> getMyWishlist(
            @AuthenticationPrincipal UserDetails userDetails,
            @ModelAttribute RestPageableRequest request) {
        return ok(wishlistService.getMyWishlist(getUserIdByToken(userDetails), request));
    }

    @GetMapping("/my-product-ids")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<List<Long>> getMyProductIds(
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(wishlistService.getMyProductIds(getUserIdByToken(userDetails)));
    }

}
