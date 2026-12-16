package com.vendora.account;

import com.vendora.account.domain.User;
import com.vendora.account.dto.DtoUserRequest;
import com.vendora.account.dto.DtoUser;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

import java.util.Optional;

public interface IUserService {

    DtoUser findUserById(Long id);

    RestPageableEntity<DtoUser> findAllUsers(RestPageableRequest request);

    DtoUser findUserByEmail(String email);

    RestPageableEntity<DtoUser> findAllUsersByRole(RoleType role, RestPageableRequest request);

    RestPageableEntity<DtoUser> searchUsersByEmail(String email, RestPageableRequest request);

    DtoUser updateUserById(Long id, DtoUserRequest input);

    void updateMyPreferences(String theme, String language);

    /** The user, or USER_NOT_FOUND. */
    User getUser(Long id);

    /** For callers that answer a missing user with a different error key. */
    Optional<User> findUser(Long id);

    void deleteForUser(Long userId);
}
