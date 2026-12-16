package com.vendora.insight.internal;

import com.vendora.insight.dto.DtoAuditLog;
import com.vendora.insight.domain.AuditLog;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class AuditLogMapper {

    public DtoAuditLog toDto(AuditLog auditLog) {
        DtoAuditLog dto = new DtoAuditLog();
        BeanUtils.copyProperties(auditLog, dto);
        if (auditLog.getUserRole() != null) {
            dto.setUserRole(auditLog.getUserRole().name());
        }
        return dto;
    }
}
