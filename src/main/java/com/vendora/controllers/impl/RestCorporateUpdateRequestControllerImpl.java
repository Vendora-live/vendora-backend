package com.vendora.controllers.impl;

import com.vendora.controllers.IRestCorporateUpdateRequestController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoCorporateCreateRequest;
import com.vendora.dto.request.DtoCorporateUpdateReviewRequest;
import com.vendora.dto.response.DtoCorporateUpdate;
import com.vendora.entities.User;
import com.vendora.enums.CorporateUpdateRequestStatus;
import com.vendora.services.ICorporateUpdateRequestService;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/corporate-applications")
@RequiredArgsConstructor
public class RestCorporateUpdateRequestControllerImpl extends RestBaseController implements IRestCorporateUpdateRequestController {

    private final ICorporateUpdateRequestService service;

    @PostMapping()
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoCorporateUpdate> createRequest(@RequestBody DtoCorporateCreateRequest request, @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        return ok(service.createRequest(userId, request));
    }

    @GetMapping("/my-request")
    @Override
    public RootEntity<DtoCorporateUpdate> findMyLatestRequest(@AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        return ok(service.findMyLatestRequest(userId));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<DtoCorporateUpdate> findRequestById(@PathVariable Long id) {
        return ok(service.findRequestById(id));
    }

    @GetMapping("/email")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<DtoCorporateUpdate> findRequestByUserEmail(@RequestParam String email) {
        return ok(service.findRequestByUserEmail(email));
    }

    @PutMapping("/{id}/review")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<DtoCorporateUpdate> reviewRequest(@PathVariable Long id, @RequestBody DtoCorporateUpdateReviewRequest reviewDto) {
        return ok(service.reviewRequest(id, reviewDto));
    }

    @GetMapping("/all-by-status")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<RestPageableEntity<DtoCorporateUpdate>> findRequestsByStatus(@RequestParam CorporateUpdateRequestStatus status, @ModelAttribute RestPageableRequest request) {
        return ok(service.findRequestsByStatus(status, request));
    }
}
