package com.vendora.insight.web;

import com.vendora.insight.dto.DtoAuditLog;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;

public interface IRestAuditLogController {

    RootEntity<RestPageableEntity<DtoAuditLog>> getAuditLogs(RestPageableRequest request);
}
