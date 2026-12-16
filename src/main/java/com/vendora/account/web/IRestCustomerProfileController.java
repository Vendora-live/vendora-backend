package com.vendora.account.web;

import com.vendora.account.dto.DtoCustomerProfileRequest;
import com.vendora.account.dto.DtoCustomerProfile;
import com.vendora.account.domain.MembershipType;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestCustomerProfileController {

    RootEntity<DtoCustomerProfile> findProfileByUserId(UserDetails userDetails);

    RootEntity<DtoCustomerProfile> updateProfileByUserId(UserDetails userDetails, DtoCustomerProfileRequest request);

    RootEntity<DtoCustomerProfile> upgradeMembershipType(UserDetails userDetails, MembershipType type);
}
