package com.vendora.catalog.internal;

import com.vendora.catalog.dto.DtoWishlistResponse;
import com.vendora.catalog.domain.Product;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Wishlist;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.internal.UserRepository;
import com.vendora.catalog.IWishlistService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class WishlistServiceImpl implements IWishlistService {

    private final WishlistRepository wishlistRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final WishlistMapper wishlistMapper;

    @Override
    @Transactional
    public DtoWishlistResponse addToWishlist(Long userId, Long productId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.PRODUCT_NOT_FOUND, productId.toString())));

        if (wishlistRepository.existsByUserIdAndProductId(userId, productId)) {
            throw new BaseException(new ErrorMessage(MessageType.WISHLIST_ALREADY_EXISTS, productId.toString()));
        }

        Wishlist wishlist = new Wishlist();
        wishlist.setUser(user);
        wishlist.setProduct(product);

        return wishlistMapper.toDto(wishlistRepository.save(wishlist));
    }

    @Override
    @Transactional
    public void removeFromWishlist(Long userId, Long itemId) {
        Wishlist wishlist = wishlistRepository.findById(itemId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.WISHLIST_ITEM_NOT_FOUND, itemId.toString())));

        if (!wishlist.getUser().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.WISHLIST_ITEM_NOT_OWNED, itemId.toString()));
        }

        wishlistRepository.delete(wishlist);
    }

    @Override
    public RestPageableEntity<DtoWishlistResponse> getMyWishlist(Long userId, RestPageableRequest request) {
        Pageable pageable = PagerUtil.toPageable(request);
        Page<Wishlist> page = wishlistRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        List<DtoWishlistResponse> dtoList = page.getContent().stream()
                .map(wishlistMapper::toDto)
                .toList();
        return PagerUtil.toPageableResponse(page, dtoList);
    }

    @Override
    @Transactional
    public void removeFromWishlistByProductId(Long userId, Long productId) {
        Wishlist wishlist = wishlistRepository.findByUserIdAndProductId(userId, productId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.WISHLIST_ITEM_NOT_FOUND, productId.toString())));
        wishlistRepository.delete(wishlist);
    }

    @Override
    public List<Long> getMyProductIds(Long userId) {
        return wishlistRepository.findProductIdsByUserId(userId);
    }
}
