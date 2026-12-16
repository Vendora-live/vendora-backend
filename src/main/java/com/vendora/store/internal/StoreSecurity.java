package com.vendora.store.internal;

import com.vendora.account.domain.User;
import com.vendora.store.IStoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/** Bean "storeSecurity" for SpEL checks such as {@code @storeSecurity.isStoreOwner(authentication, #id)}. */
@Service("storeSecurity")
@RequiredArgsConstructor
public class StoreSecurity {

    private final IStoreService storeService;

    public boolean isStoreOwner(Authentication authentication, Long storeId) {
        User currentUser = (User) authentication.getPrincipal();
        return storeService.isOwner(storeId, currentUser.getId());
    }
}
