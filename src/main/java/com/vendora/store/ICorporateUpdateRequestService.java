package com.vendora.store;

import com.vendora.store.dto.DtoCorporateCreateRequest;
import com.vendora.store.dto.DtoCorporateUpdateReviewRequest;
import com.vendora.store.dto.DtoCorporateUpdate;
import com.vendora.store.domain.CorporateUpdateRequestStatus;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;


public interface ICorporateUpdateRequestService {

    DtoCorporateUpdate createRequest(Long userId, DtoCorporateCreateRequest request);

    DtoCorporateUpdate findMyLatestRequest(Long userId);

    DtoCorporateUpdate findRequestById(Long id);

    DtoCorporateUpdate findRequestByUserEmail(String email);

    DtoCorporateUpdate reviewRequest(Long id, DtoCorporateUpdateReviewRequest reviewDto);

    RestPageableEntity<DtoCorporateUpdate> findRequestsByStatus(CorporateUpdateRequestStatus status, RestPageableRequest request);
}
