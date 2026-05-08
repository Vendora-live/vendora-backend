package com.vendora.mapper;

import com.vendora.dto.response.DtoCorporateUpdate;
import com.vendora.entities.CorporateUpdateRequest;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class CorporateUpdateMapper {

    public DtoCorporateUpdate toDto(CorporateUpdateRequest entity) {
        DtoCorporateUpdate dto = new DtoCorporateUpdate();
        BeanUtils.copyProperties(entity, dto);
        dto.setUserId(entity.getUser().getId());
        return dto;
    }
}
