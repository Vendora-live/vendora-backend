package com.vendora.insight;

import com.vendora.insight.dto.DtoAuditLog;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface IAuditLogService {

    void logAction(Long userId, RoleType userRole, String action, String details);

    RestPageableEntity<DtoAuditLog> getAuditLogs(RestPageableRequest request);
}
