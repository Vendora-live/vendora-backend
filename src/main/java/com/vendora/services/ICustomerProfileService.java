package com.vendora.services;

import com.vendora.dto.request.DtoCustomerProfileRequest;
import com.vendora.dto.response.DtoCustomerProfile;
import com.vendora.enums.MembershipType;

public interface ICustomerProfileService {

    DtoCustomerProfile findProfileByUserId(Long userId);

    DtoCustomerProfile updateProfileByUserId(Long userId, DtoCustomerProfileRequest request);

    DtoCustomerProfile upgradeMembershipType(Long userId, MembershipType type);
}
