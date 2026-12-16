package com.vendora.account;

import com.vendora.account.dto.DtoCustomerProfileRequest;
import com.vendora.account.dto.DtoCustomerProfile;
import com.vendora.account.domain.MembershipType;

public interface ICustomerProfileService {

    DtoCustomerProfile findProfileByUserId(Long userId);

    DtoCustomerProfile updateProfileByUserId(Long userId, DtoCustomerProfileRequest request);

    DtoCustomerProfile upgradeMembershipType(Long userId, MembershipType type);
}
