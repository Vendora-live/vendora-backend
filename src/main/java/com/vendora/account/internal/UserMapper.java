package com.vendora.account.internal;

import com.vendora.account.StoreIdLookup;
import com.vendora.account.dto.DtoUser;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserMapper {

    private final StoreIdLookup storeIdLookup;

    public DtoUser toDto(User user) {
        DtoUser dto = new DtoUser();
        BeanUtils.copyProperties(user, dto);
        dto.setRoleType(user.getRoleType().name());
        if (user.getRoleType() == RoleType.CORPORATE) {
            storeIdLookup.findStoreId(user.getId()).ifPresent(dto::setStoreId);
        }
        return dto;
    }
}
