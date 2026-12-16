package com.vendora.store.internal;

import com.vendora.account.StoreIdLookup;
import com.vendora.store.domain.Store;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
class StoreIdLookupImpl implements StoreIdLookup {

    private final StoreRepository storeRepository;

    @Override
    public Optional<Long> findStoreId(Long userId) {
        return storeRepository.findByOwnerId(userId).map(Store::getId);
    }
}
