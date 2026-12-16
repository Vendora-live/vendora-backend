package com.vendora.insight;

import com.vendora.insight.dto.DtoChatMessageRequest;
import com.vendora.insight.dto.DtoChatMessageResponse;

import java.util.List;

public interface IChatMessageService {

    List<DtoChatMessageResponse> saveMessages(Long historyId, List<DtoChatMessageRequest> requests, Long userId);

    List<DtoChatMessageResponse> getMessages(Long historyId, Long userId);

    void deleteByHistoryId(Long historyId);
}
