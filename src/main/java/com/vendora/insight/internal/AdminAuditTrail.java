package com.vendora.insight.internal;

import com.vendora.account.domain.RoleType;
import com.vendora.insight.IAuditLogService;
import com.vendora.shared.audit.AuditTrail;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AdminAuditTrail implements AuditTrail {

    private final IAuditLogService auditLogService;

    @Override
    public void logAdminAction(Long adminId, String action, String details) {
        auditLogService.logAction(adminId, RoleType.ADMIN, action, details);
    }
}
