package com.vendora.services;

import com.vendora.entities.User;
import com.vendora.repositories.ProductRepository;
import com.vendora.repositories.StoreRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service("securityService")
@RequiredArgsConstructor
public class SecurityService {

    private final StoreRepository storeRepository;
    private final ProductRepository productRepository;

    public boolean isStoreOwner(Authentication authentication, Long storeId) {
        User currentUser = (User) authentication.getPrincipal();
        return storeRepository.findByIdAndOwnerId(storeId, currentUser.getId()).isPresent();
    }

    public boolean isProductOwner(Authentication authentication, Long productId) {
        User currentUser = (User) authentication.getPrincipal();
        return productRepository.findByIdAndStoreOwnerId(productId, currentUser.getId()).isPresent();
    }

    public boolean isOwnUser(Authentication authentication, Long userId) {
        User currentUser = (User) authentication.getPrincipal();
        return currentUser.getId().equals(userId);
    }
}
