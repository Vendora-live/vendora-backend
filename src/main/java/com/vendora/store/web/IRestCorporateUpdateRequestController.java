package com.vendora.store.web;

import com.vendora.store.dto.DtoCorporateCreateRequest;
import com.vendora.store.dto.DtoCorporateUpdateReviewRequest;
import com.vendora.store.dto.DtoCorporateUpdate;
import com.vendora.store.domain.CorporateUpdateRequestStatus;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestCorporateUpdateRequestController {

    RootEntity<DtoCorporateUpdate> createRequest(DtoCorporateCreateRequest request, UserDetails userDetails);

    RootEntity<DtoCorporateUpdate> findMyLatestRequest(UserDetails userDetails);

    RootEntity<DtoCorporateUpdate> findRequestById(Long id);

    RootEntity<DtoCorporateUpdate> findRequestByUserEmail(String email);

    RootEntity<DtoCorporateUpdate> reviewRequest(Long id, DtoCorporateUpdateReviewRequest reviewDto);

    RootEntity<RestPageableEntity<DtoCorporateUpdate>> findRequestsByStatus(CorporateUpdateRequestStatus status, RestPageableRequest request);
}
