package com.vendora.account.web;

import com.vendora.account.dto.DtoUserRequest;
import com.vendora.account.dto.DtoUser;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import com.vendora.account.dto.DtoPreferencesRequest;

public interface IRestUserController {

    RootEntity<DtoUser> findUserById(Long id);

    RootEntity<RestPageableEntity<DtoUser>> findAllUsers(RestPageableRequest request);

    RootEntity<DtoUser> findUserByEmail(String email);

    RootEntity<RestPageableEntity<DtoUser>> findAllUsersByRole(RoleType role, RestPageableRequest request);

    RootEntity<RestPageableEntity<DtoUser>> searchUsersByEmail(String email, RestPageableRequest request);

    RootEntity<DtoUser> updateUserById(Long id, DtoUserRequest input);

    RootEntity<Void> deleteUserById(Long id);

    RootEntity<Void> updateMyPreferences(DtoPreferencesRequest request);
}
