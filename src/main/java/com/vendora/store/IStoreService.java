package com.vendora.store;

import com.vendora.store.dto.DtoStoreRequest;
import com.vendora.store.dto.DtoStore;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.User;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

import java.util.Optional;

public interface IStoreService {

    DtoStore createStore(DtoStoreRequest input, Long authenticatedUserId);

    DtoStore findStoreById(Long id);

    RestPageableEntity<DtoStore> findAllStores(RestPageableRequest request);

    DtoStore updateStoreById(Long id, DtoStoreRequest input, Long authenticatedUserId);

    void deleteStoreById(Long id, Long authenticatedUserId);

    RestPageableEntity<DtoStore> findMyStores(Long authenticatedUserId, RestPageableRequest request);

    DtoStore createStoreForCorporateUpgradeRole(User user, DtoStoreRequest input);

    Optional<Store> findByOwnerId(Long userId);

    /** Same as findByOwnerId but tolerates an owner with several stores: the first one. */
    Optional<Store> findFirstByOwnerId(Long userId);

    boolean isOwner(Long storeId, Long userId);

    /** The store, or STORE_NOT_FOUND. */
    Store getStore(Long storeId);

    /** The store if it belongs to the user. */
    Optional<Store> findOwnedStore(Long storeId, Long userId);

    void deleteForUser(Long userId);
}
