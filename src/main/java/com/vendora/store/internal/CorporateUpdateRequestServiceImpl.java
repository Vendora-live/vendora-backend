package com.vendora.store.internal;

import com.vendora.store.dto.DtoCorporateCreateRequest;
import com.vendora.store.dto.DtoCorporateUpdateReviewRequest;
import com.vendora.store.dto.DtoStoreRequest;
import com.vendora.store.dto.DtoCorporateUpdate;
import com.vendora.store.dto.DtoStore;
import com.vendora.store.domain.CorporateUpdateRequest;
import com.vendora.account.domain.User;
import com.vendora.store.domain.CorporateUpdateRequestStatus;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.IUserService;
import com.vendora.shared.audit.AuditTrail;
import com.vendora.store.CorporateUpgradeApproved;
import com.vendora.store.ICorporateUpdateRequestService;
import com.vendora.store.IStoreService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CorporateUpdateRequestServiceImpl implements ICorporateUpdateRequestService {

    private final CorporateUpdateRequestRepository corporateUpdateRequestRepository;
    private final IUserService userService;
    private final IStoreService storeService;
    private final AuditTrail auditTrail;
    private final CorporateUpdateMapper corporateUpdateMapper;
    private final ApplicationEventPublisher eventPublisher;

    private Long currentAdminId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof User u) return u.getId();
        return null;
    }

    @Override
    @Transactional
    public DtoCorporateUpdate createRequest(Long userId, DtoCorporateCreateRequest request) {
        if (corporateUpdateRequestRepository.existsByUserIdAndStatus(userId, CorporateUpdateRequestStatus.PENDING)) {
            throw new BaseException(new ErrorMessage(MessageType.UPGRADE_ALREADY_REQUESTED, null));
        }

        User user = userService.getUser(userId);

        CorporateUpdateRequest newRequest = new CorporateUpdateRequest();
        newRequest.setUser(user);
        newRequest.setCompanyName(request.getCompanyName());
        newRequest.setReason(request.getReason());
        newRequest.setStatus(CorporateUpdateRequestStatus.PENDING);

        CorporateUpdateRequest saved = corporateUpdateRequestRepository.save(newRequest);
        return corporateUpdateMapper.toDto(saved);
    }

    @Override
    public DtoCorporateUpdate findMyLatestRequest(Long userId) {
        return corporateUpdateRequestRepository.findTopByUserIdOrderByCreatedAtDesc(userId)
                .map(corporateUpdateMapper::toDto)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.UPGRADE_REQUEST_NOT_FOUND, userId.toString())));
    }

    @Override
    public DtoCorporateUpdate findRequestById(Long id) {
        return corporateUpdateRequestRepository.findById(id)
                .map(corporateUpdateMapper::toDto)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.UPGRADE_REQUEST_NOT_FOUND_BY_ID, id.toString())));
    }

    @Override
    public DtoCorporateUpdate findRequestByUserEmail(String email) {
        return corporateUpdateRequestRepository.findByUserEmail(email)
                .map(corporateUpdateMapper::toDto)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.UPGRADE_REQUEST_NOT_FOUND_BY_EMAIL, email)));
    }

    @Override
    @Transactional
    public DtoCorporateUpdate reviewRequest(Long id, DtoCorporateUpdateReviewRequest reviewDto) {
        CorporateUpdateRequest request = corporateUpdateRequestRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.UPGRADE_REQUEST_NOT_FOUND, id.toString())));

        if (request.getStatus() != CorporateUpdateRequestStatus.PENDING) {
            throw new BaseException(new ErrorMessage(MessageType.NOT_PENDING_REQUEST, null));
        }

        request.setStatus(reviewDto.getStatus());
        request.setAdminNote(reviewDto.getAdminNote());

        if (reviewDto.getStatus() == CorporateUpdateRequestStatus.APPROVED) {
            User user = request.getUser();
            user.setRoleType(RoleType.CORPORATE);

            DtoStoreRequest storeRequest = new DtoStoreRequest();
            storeRequest.setName(request.getCompanyName());

            DtoStore dtoStore = storeService.createStoreForCorporateUpgradeRole(user, storeRequest);
            eventPublisher.publishEvent(new CorporateUpgradeApproved(user.getId()));
        }

        CorporateUpdateRequest updated = corporateUpdateRequestRepository.save(request);

        Long adminId = currentAdminId();
        if (adminId != null) {
            auditTrail.logAdminAction(adminId, "CORPORATE_REQUEST_REVIEWED",
                    "Request id=" + id + " → " + reviewDto.getStatus()
                    + " | applicant=" + request.getUser().getEmail());
        }

        return corporateUpdateMapper.toDto(updated);
    }

    @Override
    public RestPageableEntity<DtoCorporateUpdate> findRequestsByStatus(CorporateUpdateRequestStatus status, RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<CorporateUpdateRequest> corporateUpdateRequestPage = corporateUpdateRequestRepository.findAllByStatus(status, pageable);

        List<DtoCorporateUpdate> dtoList = corporateUpdateRequestPage.getContent().stream()
                .map(corporateUpdateMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(corporateUpdateRequestPage, dtoList);
    }

}
