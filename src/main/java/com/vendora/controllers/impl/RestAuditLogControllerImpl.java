package com.vendora.controllers.impl;

import com.vendora.controllers.IRestAuditLogController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.response.DtoAuditLog;
import com.vendora.services.IAuditLogService;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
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
