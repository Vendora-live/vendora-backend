package com.vendora.services;

import com.vendora.dto.request.DtoChatMessageRequest;
import com.vendora.dto.response.DtoChatMessageResponse;

import java.util.List;

public interface IChatMessageService {

    List<DtoChatMessageResponse> saveMessages(Long historyId, List<DtoChatMessageRequest> requests, Long userId);

    List<DtoChatMessageResponse> getMessages(Long historyId, Long userId);

    void deleteByHistoryId(Long historyId);
}
