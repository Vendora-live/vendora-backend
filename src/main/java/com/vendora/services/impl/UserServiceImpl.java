package com.vendora.services.impl;

import com.vendora.dto.request.DtoUserRequest;
import com.vendora.dto.response.DtoUser;
import com.vendora.entities.User;
import com.vendora.enums.RoleType;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.repositories.*;
import com.vendora.services.IAuditLogService;
import com.vendora.services.IUserService;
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
public class UserServiceImpl implements IUserService {

    private final UserRepository userRepository;
    private final IAuditLogService auditLogService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final CorporateUpdateRequestRepository corporateUpdateRequestRepository;
    private final ReviewRepository reviewRepository;
    private final PaymentRepository paymentRepository;
    private final ShipmentRepository shipmentRepository;
    private final OrderRepository orderRepository;
    private final AddressRepository addressRepository;

    private Long currentAdminId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof User u) return u.getId();
        return null;
    }

    private DtoUser dtoTransformation(User user) {
        DtoUser dtoUser = new DtoUser();
        BeanUtils.copyProperties(user, dtoUser);
        dtoUser.setRoleType(user.getRoleType().name());
        if (user.getRoleType().equals(RoleType.CORPORATE) && user.getStore() != null) {
            dtoUser.setStoreId(user.getStore().getId());
        }
        return dtoUser;
    }

    @Override
    public DtoUser findUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, id.toString())));

        return dtoTransformation(user);
    }

    @Override
    public RestPageableEntity<DtoUser> findAllUsers(RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<User> userPage = userRepository.findAll(pageable);

        List<DtoUser> dtoList = userPage.getContent().stream()
                .map(this::dtoTransformation)
                .toList();

        return PagerUtil.toPageableResponse(userPage, dtoList);
    }

    @Override
    public DtoUser findUserByEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND_BY_EMAIL, email)));
        return dtoTransformation(user);
    }

    @Override
    public RestPageableEntity<DtoUser> findAllUsersByRole(RoleType role, RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<User> userPage = userRepository.findAllByRoleType(role, pageable);

        List<DtoUser> dtoList = userPage.getContent().stream()
                .map(this::dtoTransformation)
                .toList();

        return PagerUtil.toPageableResponse(userPage, dtoList);
    }

    @Override
    public RestPageableEntity<DtoUser> searchUsersByEmail(String email, RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);
        Page<User> userPage = userRepository.findAllByEmailContainingIgnoreCase(email, pageable);

        List<DtoUser> dtoList = userPage.getContent().stream()
                .map(this::dtoTransformation)
                .toList();

        return PagerUtil.toPageableResponse(userPage, dtoList);
    }

    @Override
    @Transactional
    public DtoUser updateUserById(Long id, DtoUserRequest input) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, id.toString())));

        user.setEmail(input.getEmail());
        user.setPasswordHash(input.getPassword());
        user.setRoleType(RoleType.valueOf(input.getRoleType().toUpperCase()));

        userRepository.save(user);

        Long adminId = currentAdminId();
        if (adminId != null) {
            auditLogService.logAction(adminId, RoleType.ADMIN, "USER_UPDATED",
                    "Updated user id=" + id + " email=" + user.getEmail());
        }

        return dtoTransformation(user);
    }

    @Override
    @Transactional
    public void deleteUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, id.toString())));

        Long adminId = currentAdminId();
        if (adminId != null) {
            auditLogService.logAction(adminId, RoleType.ADMIN, "USER_DELETED",
                    "Deleted user id=" + id + " email=" + user.getEmail());
        }

        // Tokens
        refreshTokenRepository.deleteAllByUser(user);
        verificationTokenRepository.deleteAllByUser(user);

        // Corporate requests
        corporateUpdateRequestRepository.deleteAllByUser(user);

        // Reviews
        reviewRepository.deleteAllByUserId(id);

        // Payments & Shipments (reference orders — must go before orders)
        paymentRepository.deleteAllByUserId(id);
        shipmentRepository.deleteAllByUserId(id);

        // Order items → sub-orders → parent orders
        orderRepository.deleteOrderItemsByUserId(id);
        orderRepository.deleteSubOrdersByUserId(id);
        orderRepository.deleteAllByUserId(id);

        // Addresses (after orders, since orders hold address FK)
        addressRepository.deleteAllByUserId(id);

        // User — cascades Store, Cart, CustomerProfile
        userRepository.delete(user);
    }
}
