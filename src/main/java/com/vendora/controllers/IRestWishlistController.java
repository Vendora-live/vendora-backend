package com.vendora.controllers;

import com.vendora.dto.request.DtoAddToWishlistRequest;
import com.vendora.dto.response.DtoWishlistResponse;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

public interface IRestWishlistController {

    RootEntity<DtoWishlistResponse> addToWishlist(DtoAddToWishlistRequest request, UserDetails userDetails);

    RootEntity<Void> removeFromWishlist(Long id, UserDetails userDetails);

    RootEntity<Void> removeFromWishlistByProductId(Long productId, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoWishlistResponse>> getMyWishlist(UserDetails userDetails, RestPageableRequest request);

    RootEntity<List<Long>> getMyProductIds(UserDetails userDetails);
}
