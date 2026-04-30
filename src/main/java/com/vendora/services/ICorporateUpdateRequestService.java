package com.vendora.services;

import com.vendora.dto.request.DtoCorporateCreateRequest;
import com.vendora.dto.request.DtoCorporateUpdateReviewRequest;
import com.vendora.dto.response.DtoCorporateUpdate;
import com.vendora.enums.CorporateUpdateRequestStatus;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;


public interface ICorporateUpdateRequestService {

    DtoCorporateUpdate createRequest(Long userId, DtoCorporateCreateRequest request);

    DtoCorporateUpdate findMyLatestRequest(Long userId);

    DtoCorporateUpdate findRequestById(Long id);

    DtoCorporateUpdate findRequestByUserEmail(String email);

    DtoCorporateUpdate reviewRequest(Long id, DtoCorporateUpdateReviewRequest reviewDto);

    RestPageableEntity<DtoCorporateUpdate> findRequestsByStatus(CorporateUpdateRequestStatus status, RestPageableRequest request);
}
