package com.vendora.store.web;

import com.vendora.store.dto.DtoStoreRequest;
import com.vendora.store.dto.DtoStore;
import com.vendora.insight.dto.DtoStoreSummary;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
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
