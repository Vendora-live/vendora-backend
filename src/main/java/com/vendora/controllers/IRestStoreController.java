package com.vendora.controllers;

import com.vendora.dto.request.DtoStoreRequest;
import com.vendora.dto.response.DtoStore;
import com.vendora.dto.response.DtoStoreSummary;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestStoreController {

    RootEntity<DtoStore> createStore(DtoStoreRequest input, UserDetails userDetails);

    RootEntity<DtoStore> findStoreById(Long id);

    RootEntity<RestPageableEntity<DtoStore>> findAllStores(RestPageableRequest request);

    RootEntity<DtoStore> updateStoreById(Long id, DtoStoreRequest input, UserDetails userDetails);

    RootEntity<Void> deleteStoreById(Long id, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoStore>> findMyStores(UserDetails userDetails, RestPageableRequest request);

    RootEntity<DtoStoreSummary> getStoreSummary(Long id);
}
