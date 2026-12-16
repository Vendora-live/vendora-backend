package com.vendora.store;

import com.vendora.store.dto.DtoStoreRequest;
import com.vendora.store.dto.DtoStore;
import com.vendora.account.domain.User;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface IStoreService {

    DtoStore createStore(DtoStoreRequest input, Long authenticatedUserId);

    DtoStore findStoreById(Long id);

    RestPageableEntity<DtoStore> findAllStores(RestPageableRequest request);

    DtoStore updateStoreById(Long id, DtoStoreRequest input, Long authenticatedUserId);

    void deleteStoreById(Long id, Long authenticatedUserId);

    RestPageableEntity<DtoStore> findMyStores(Long authenticatedUserId, RestPageableRequest request);

    DtoStore createStoreForCorporateUpgradeRole(User user, DtoStoreRequest input);
}
