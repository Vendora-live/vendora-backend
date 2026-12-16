package com.vendora.insight.internal;

import com.vendora.account.domain.RoleType;
import com.vendora.insight.IAuditLogService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AdminAuditTrailTest {

    @Test
    void logs_the_action_through_the_audit_log_service_with_the_admin_role() {
        IAuditLogService auditLogService = mock(IAuditLogService.class);

        new AdminAuditTrail(auditLogService).logAdminAction(5L, "USER_UPDATED", "Updated user id=9");

        verify(auditLogService).logAction(5L, RoleType.ADMIN, "USER_UPDATED", "Updated user id=9");
    }
}
