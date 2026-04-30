package com.vendora.controllers;

import com.vendora.dto.response.DtoAuditLog;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;

public interface IRestAuditLogController {

    RootEntity<RestPageableEntity<DtoAuditLog>> getAuditLogs(RestPageableRequest request);
}
