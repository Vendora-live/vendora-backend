package com.vendora.services;

import com.vendora.dto.response.DtoWishlistResponse;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

import java.util.List;

public interface IWishlistService {

    DtoWishlistResponse addToWishlist(Long userId, Long productId);

    void removeFromWishlist(Long userId, Long itemId);

    void removeFromWishlistByProductId(Long userId, Long productId);

    RestPageableEntity<DtoWishlistResponse> getMyWishlist(Long userId, RestPageableRequest request);

    List<Long> getMyProductIds(Long userId);
}
