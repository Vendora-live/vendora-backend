package com.vendora.catalog.web;

import com.vendora.catalog.dto.DtoAddToWishlistRequest;
import com.vendora.catalog.dto.DtoWishlistResponse;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

public interface IRestWishlistController {

    RootEntity<DtoWishlistResponse> addToWishlist(DtoAddToWishlistRequest request, UserDetails userDetails);

    RootEntity<Void> removeFromWishlist(Long id, UserDetails userDetails);

    RootEntity<Void> removeFromWishlistByProductId(Long productId, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoWishlistResponse>> getMyWishlist(UserDetails userDetails, RestPageableRequest request);

    RootEntity<List<Long>> getMyProductIds(UserDetails userDetails);
}
