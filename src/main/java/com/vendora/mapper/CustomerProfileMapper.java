package com.vendora.mapper;

import com.vendora.dto.response.DtoCustomerProfile;
import com.vendora.entities.CustomerProfile;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class CustomerProfileMapper {

    public DtoCustomerProfile toDto(CustomerProfile profile) {
        DtoCustomerProfile dto = new DtoCustomerProfile();
        BeanUtils.copyProperties(profile, dto);
        dto.setUserId(profile.getUser().getId());
        return dto;
    }
}
