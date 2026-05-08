package com.vendora.mapper;

import com.vendora.dto.response.DtoUser;
import com.vendora.entities.User;
import com.vendora.enums.RoleType;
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
