package com.vendora.account.internal;

import com.vendora.account.dto.DtoUserRequest;
import com.vendora.account.dto.DtoUser;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.shared.audit.AuditTrail;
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
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements IUserService {

    private final UserRepository userRepository;
    private final AuditTrail auditTrail;
    private final UserMapper userMapper;
    private final RefreshTokenRepository refreshTokenRepository;
    private final VerificationTokenRepository verificationTokenRepository;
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
            auditTrail.logAdminAction(adminId, "USER_UPDATED",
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
    public User getUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, id.toString())));
    }

    @Override
    public Optional<User> findUser(Long id) {
        return userRepository.findById(id);
    }

    @Override
    public void deleteForUser(Long userId) {
        User user = userRepository.getReferenceById(userId);
        refreshTokenRepository.deleteAllByUser(user);
        verificationTokenRepository.deleteAllByUser(user);
        addressRepository.deleteAllByUserId(userId);
        userRepository.delete(user);
    }
}
