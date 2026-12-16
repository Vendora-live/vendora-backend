package com.vendora.insight.web;

import com.vendora.insight.IStoreSummaryService;
import com.vendora.insight.dto.DtoStoreSummary;
import com.vendora.shared.utils.RootEntity;
import com.vendora.shared.web.RestBaseController;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stores")
@RequiredArgsConstructor
public class RestStoreSummaryControllerImpl extends RestBaseController implements IRestStoreSummaryController {

    private final IStoreSummaryService storeSummaryService;

    @GetMapping("/{id}/summary")
    @PreAuthorize("hasRole('CORPORATE') and @storeSecurity.isStoreOwner(authentication, #id)")
    @Override
    public RootEntity<DtoStoreSummary> getStoreSummary(@PathVariable Long id) {
        return ok(storeSummaryService.getSummary(id));
    }
}
