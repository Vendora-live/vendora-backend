package com.vendora.account.internal;

import com.vendora.account.dto.DtoUserRequest;
import com.vendora.account.dto.DtoUser;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.order.internal.OrderRepository;
import com.vendora.payment.internal.PaymentRepository;
import com.vendora.review.internal.ReviewRepository;
import com.vendora.shipping.internal.ShipmentRepository;
import com.vendora.store.internal.CorporateUpdateRequestRepository;
import com.vendora.insight.IAuditLogService;
import com.vendora.account.IUserService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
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
    private final UserMapper userMapper;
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

    @Override
    public DtoUser findUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, id.toString())));

        return userMapper.toDto(user);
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
                .map(userMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(userPage, dtoList);
    }

    @Override
    public DtoUser findUserByEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND_BY_EMAIL, email)));
        return userMapper.toDto(user);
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
                .map(userMapper::toDto)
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
                .map(userMapper::toDto)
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

        return userMapper.toDto(user);
    }

    @Override
    @Transactional
    public void updateMyPreferences(String theme, String language) {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        User currentUser = (User) principal;
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, currentUser.getId().toString())));

        if (theme != null && !theme.isBlank()) {
            user.setPreferredTheme(theme);
        }
        if (language != null && !language.isBlank()) {
            user.setPreferredLanguage(language);
        }
        userRepository.save(user);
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
