package com.vendora.services;

import com.vendora.dto.request.DtoUserRequest;
import com.vendora.dto.response.DtoUser;
import com.vendora.enums.RoleType;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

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
