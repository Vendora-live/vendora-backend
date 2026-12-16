package com.vendora.insight.internal;

import com.vendora.insight.dto.DtoChatHistory;
import com.vendora.insight.domain.ChatHistory;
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
