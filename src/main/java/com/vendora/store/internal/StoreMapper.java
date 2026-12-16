package com.vendora.store.internal;

import com.vendora.store.dto.DtoStore;
import com.vendora.store.domain.Store;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class StoreMapper {

    public DtoStore toDto(Store store) {
        DtoStore dto = new DtoStore();
        BeanUtils.copyProperties(store, dto);
        if (store.getOwner() != null) {
            dto.setOwnerId(store.getOwner().getId());
        }
        return dto;
    }
}
