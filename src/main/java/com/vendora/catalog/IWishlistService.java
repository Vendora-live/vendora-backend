package com.vendora.catalog;

import com.vendora.catalog.dto.DtoWishlistResponse;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

import java.util.List;

public interface IWishlistService {

    DtoWishlistResponse addToWishlist(Long userId, Long productId);

    void removeFromWishlist(Long userId, Long itemId);

    void removeFromWishlistByProductId(Long userId, Long productId);

    RestPageableEntity<DtoWishlistResponse> getMyWishlist(Long userId, RestPageableRequest request);

    List<Long> getMyProductIds(Long userId);

    /** Everyone who has this product among their favourites. */
    List<Long> findUserIdsByProductId(Long productId);
}
