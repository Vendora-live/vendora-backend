package com.vendora.account.internal;

import com.vendora.account.dto.DtoUser;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public DtoUser toDto(User user) {
        DtoUser dto = new DtoUser();
        BeanUtils.copyProperties(user, dto);
        dto.setRoleType(user.getRoleType().name());
        if (user.getRoleType() == RoleType.CORPORATE && user.getStore() != null) {
            dto.setStoreId(user.getStore().getId());
        }
        return dto;
    }
}
