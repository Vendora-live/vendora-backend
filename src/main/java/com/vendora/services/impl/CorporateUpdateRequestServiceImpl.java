package com.vendora.services.impl;

import com.vendora.dto.request.DtoCorporateCreateRequest;
import com.vendora.dto.request.DtoCorporateUpdateReviewRequest;
import com.vendora.dto.request.DtoStoreRequest;
import com.vendora.dto.response.DtoCorporateUpdate;
import com.vendora.dto.response.DtoStore;
import com.vendora.entities.CorporateUpdateRequest;
import com.vendora.entities.User;
import com.vendora.enums.CorporateUpdateRequestStatus;
import com.vendora.enums.RoleType;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.repositories.CartRepository;
import com.vendora.repositories.CorporateUpdateRequestRepository;
import com.vendora.repositories.UserRepository;
import com.vendora.services.IAuditLogService;
import com.vendora.services.ICorporateUpdateRequestService;
import com.vendora.services.IStoreService;
import com.vendora.utils.PagerUtil;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CorporateUpdateRequestServiceImpl implements ICorporateUpdateRequestService {

    private final CorporateUpdateRequestRepository corporateUpdateRequestRepository;
    private final UserRepository userRepository;
    private final IStoreService storeService;
    private final CartRepository cartRepository;
    private final IAuditLogService auditLogService;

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

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

        CorporateUpdateRequest newRequest = new CorporateUpdateRequest();
        newRequest.setUser(user);
        newRequest.setCompanyName(request.getCompanyName());
        newRequest.setReason(request.getReason());
        newRequest.setStatus(CorporateUpdateRequestStatus.PENDING);

        CorporateUpdateRequest saved = corporateUpdateRequestRepository.save(newRequest);
        return mapToDto(saved);
    }

    @Override
    public DtoCorporateUpdate findMyLatestRequest(Long userId) {
        return corporateUpdateRequestRepository.findTopByUserIdOrderByCreatedAtDesc(userId)
                .map(this::mapToDto)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.UPGRADE_REQUEST_NOT_FOUND, userId.toString())));
    }

    @Override
    public DtoCorporateUpdate findRequestById(Long id) {
        return corporateUpdateRequestRepository.findById(id)
                .map(this::mapToDto)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.UPGRADE_REQUEST_NOT_FOUND_BY_ID, id.toString())));
    }

    @Override
    public DtoCorporateUpdate findRequestByUserEmail(String email) {
        return corporateUpdateRequestRepository.findByUserEmail(email)
                .map(this::mapToDto)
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
            userRepository.save(user);

            cartRepository.delete(user.getCart());

            DtoStoreRequest storeRequest = new DtoStoreRequest();
            storeRequest.setName(request.getCompanyName());

            DtoStore dtoStore = storeService.createStoreForCorporateUpgradeRole(user, storeRequest);
        }

        CorporateUpdateRequest updated = corporateUpdateRequestRepository.save(request);

        Long adminId = currentAdminId();
        if (adminId != null) {
            auditLogService.logAction(adminId, RoleType.ADMIN, "CORPORATE_REQUEST_REVIEWED",
                    "Request id=" + id + " → " + reviewDto.getStatus()
                    + " | applicant=" + request.getUser().getEmail());
        }

        return mapToDto(updated);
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
                .map(this::mapToDto)
                .toList();

        return PagerUtil.toPageableResponse(corporateUpdateRequestPage, dtoList);
    }

    private DtoCorporateUpdate mapToDto(CorporateUpdateRequest entity) {
        DtoCorporateUpdate dto = new DtoCorporateUpdate();
        BeanUtils.copyProperties(entity, dto);
        dto.setUserId(entity.getUser().getId());
        return dto;
    }
}
