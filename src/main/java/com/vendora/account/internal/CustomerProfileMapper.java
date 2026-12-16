package com.vendora.account.internal;

import com.vendora.account.dto.DtoCustomerProfile;
import com.vendora.account.domain.CustomerProfile;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class CustomerProfileMapper {

    public DtoCustomerProfile toDto(CustomerProfile profile) {
        DtoCustomerProfile dto = new DtoCustomerProfile();
        BeanUtils.copyProperties(profile, dto);
        // enum -> String: copyProperties skips it silently
        dto.setMembershipType(profile.getMembershipType() != null ? profile.getMembershipType().name() : null);
        dto.setUserId(profile.getUser().getId());
        dto.setFirstName(profile.getUser().getFirstName());
        dto.setLastName(profile.getUser().getLastName());
        return dto;
    }
}
