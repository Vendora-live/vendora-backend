package com.vendora.store.internal;

import com.vendora.store.dto.DtoCorporateUpdate;
import com.vendora.store.domain.CorporateUpdateRequest;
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
