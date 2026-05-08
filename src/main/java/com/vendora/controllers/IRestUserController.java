package com.vendora.controllers;

import com.vendora.dto.request.DtoUserRequest;
import com.vendora.dto.response.DtoUser;
import com.vendora.enums.RoleType;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import com.vendora.dto.request.DtoPreferencesRequest;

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
