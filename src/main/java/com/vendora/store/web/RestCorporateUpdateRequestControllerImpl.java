package com.vendora.store.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.store.dto.DtoCorporateCreateRequest;
import com.vendora.store.dto.DtoCorporateUpdateReviewRequest;
import com.vendora.store.dto.DtoCorporateUpdate;
import com.vendora.account.domain.User;
import com.vendora.store.domain.CorporateUpdateRequestStatus;
import com.vendora.store.ICorporateUpdateRequestService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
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
