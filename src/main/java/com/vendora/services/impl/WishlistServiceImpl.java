package com.vendora.services.impl;

import com.vendora.dto.response.DtoWishlistResponse;
import com.vendora.entities.Product;
import com.vendora.entities.User;
import com.vendora.entities.Wishlist;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.mapper.WishlistMapper;
import com.vendora.repositories.ProductRepository;
import com.vendora.repositories.UserRepository;
import com.vendora.repositories.WishlistRepository;
import com.vendora.services.IWishlistService;
import com.vendora.utils.PagerUtil;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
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
