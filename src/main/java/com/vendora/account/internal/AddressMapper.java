package com.vendora.account.internal;

import com.vendora.account.dto.DtoAddress;
import com.vendora.account.domain.Address;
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
