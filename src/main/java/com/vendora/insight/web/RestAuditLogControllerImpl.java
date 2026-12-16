package com.vendora.insight.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.insight.dto.DtoAuditLog;
import com.vendora.insight.IAuditLogService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class RestAuditLogControllerImpl extends RestBaseController implements IRestAuditLogController {

    private final IAuditLogService auditLogService;

    // eğer getmapping client tarafında sorun çıkartırsa post mapping e çek.
    @GetMapping("/audit-logs")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<RestPageableEntity<DtoAuditLog>> getAuditLogs(@ModelAttribute RestPageableRequest request) {
        return ok(auditLogService.getAuditLogs(request));
    }
}
