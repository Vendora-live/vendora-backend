package com.vendora.controllers;

import com.vendora.dto.request.DtoCustomerProfileRequest;
import com.vendora.dto.response.DtoCustomerProfile;
import com.vendora.enums.MembershipType;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestCustomerProfileController {

    RootEntity<DtoCustomerProfile> findProfileByUserId(UserDetails userDetails);

    RootEntity<DtoCustomerProfile> updateProfileByUserId(UserDetails userDetails, DtoCustomerProfileRequest request);

    RootEntity<DtoCustomerProfile> upgradeMembershipType(UserDetails userDetails, MembershipType type);
}
