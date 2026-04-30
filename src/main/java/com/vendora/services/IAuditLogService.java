package com.vendora.services;

import com.vendora.dto.response.DtoAuditLog;
import com.vendora.enums.RoleType;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface IAuditLogService {

    void logAction(Long userId, RoleType userRole, String action, String details);

    RestPageableEntity<DtoAuditLog> getAuditLogs(RestPageableRequest request);
}
