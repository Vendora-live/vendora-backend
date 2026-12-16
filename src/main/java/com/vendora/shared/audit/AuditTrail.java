package com.vendora.shared.audit;

/** Write side of the admin audit log, so modules can record admin actions without knowing the insight module. */
public interface AuditTrail {

    void logAdminAction(Long adminId, String action, String details);
}
