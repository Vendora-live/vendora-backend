package com.vendora.account;

import com.vendora.account.dto.DtoUserRequest;
import com.vendora.account.dto.DtoUser;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface IUserService {

    DtoUser findUserById(Long id);

    RestPageableEntity<DtoUser> findAllUsers(RestPageableRequest request);

    DtoUser findUserByEmail(String email);

    RestPageableEntity<DtoUser> findAllUsersByRole(RoleType role, RestPageableRequest request);

    RestPageableEntity<DtoUser> searchUsersByEmail(String email, RestPageableRequest request);

    DtoUser updateUserById(Long id, DtoUserRequest input);

    void deleteUserById(Long id);

    void updateMyPreferences(String theme, String language);
}
