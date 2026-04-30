package com.vendora.controllers;

import com.vendora.dto.request.DtoCorporateCreateRequest;
import com.vendora.dto.request.DtoCorporateUpdateReviewRequest;
import com.vendora.dto.response.DtoCorporateUpdate;
import com.vendora.enums.CorporateUpdateRequestStatus;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestCorporateUpdateRequestController {

    RootEntity<DtoCorporateUpdate> createRequest(DtoCorporateCreateRequest request, UserDetails userDetails);

    RootEntity<DtoCorporateUpdate> findMyLatestRequest(UserDetails userDetails);

    RootEntity<DtoCorporateUpdate> findRequestById(Long id);

    RootEntity<DtoCorporateUpdate> findRequestByUserEmail(String email);

    RootEntity<DtoCorporateUpdate> reviewRequest(Long id, DtoCorporateUpdateReviewRequest reviewDto);

    RootEntity<RestPageableEntity<DtoCorporateUpdate>> findRequestsByStatus(CorporateUpdateRequestStatus status, RestPageableRequest request);
}
