package com.vendora.insight.internal;

import com.vendora.insight.dto.DtoAuditLog;
import com.vendora.insight.domain.AuditLog;
import com.vendora.account.domain.RoleType;
import com.vendora.insight.IAuditLogService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuditLogServiceImpl implements IAuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final AuditLogMapper auditLogMapper;

    @Override
    public void logAction(Long userId, RoleType userRole, String action, String details) {
        AuditLog log = new AuditLog();
        log.setUserId(userId);
        log.setUserRole(userRole);
        log.setAction(action);
        log.setDetails(details);
        auditLogRepository.save(log);
    }

    @Override
    public RestPageableEntity<DtoAuditLog> getAuditLogs(RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("createdAt");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<AuditLog> logPage = auditLogRepository.findAll(pageable);

        List<DtoAuditLog> dtoList = logPage.getContent().stream()
                .map(auditLogMapper::toDto)
                .collect(Collectors.toList());

        return PagerUtil.toPageableResponse(logPage, dtoList);
    }

}
