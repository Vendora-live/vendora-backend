package com.vendora.services;

import com.vendora.dto.request.DtoStoreRequest;
import com.vendora.dto.response.DtoStore;
import com.vendora.entities.User;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface IStoreService {

    DtoStore createStore(DtoStoreRequest input, Long authenticatedUserId);

    DtoStore findStoreById(Long id);

    RestPageableEntity<DtoStore> findAllStores(RestPageableRequest request);

    DtoStore updateStoreById(Long id, DtoStoreRequest input, Long authenticatedUserId);

    void deleteStoreById(Long id, Long authenticatedUserId);

    RestPageableEntity<DtoStore> findMyStores(Long authenticatedUserId, RestPageableRequest request);

    DtoStore createStoreForCorporateUpgradeRole(User user, DtoStoreRequest input);
}
