package com.vendora.mapper;

import com.vendora.dto.response.DtoChatHistory;
import com.vendora.entities.ChatHistory;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class ChatHistoryMapper {

    public DtoChatHistory toDto(ChatHistory entity) {
        DtoChatHistory dto = new DtoChatHistory();
        BeanUtils.copyProperties(entity, dto);
        return dto;
    }
}
