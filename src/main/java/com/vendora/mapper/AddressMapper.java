package com.vendora.mapper;

import com.vendora.dto.response.DtoAddress;
import com.vendora.entities.Address;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class AddressMapper {

    public DtoAddress toDto(Address address) {
        DtoAddress dto = new DtoAddress();
        BeanUtils.copyProperties(address, dto);
        return dto;
    }
}
