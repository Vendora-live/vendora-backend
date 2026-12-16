package com.vendora.insight;

import com.vendora.insight.dto.DtoChatHistoryRequest;
import com.vendora.insight.dto.DtoChatHistory;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface IChatHistoryService {
    DtoChatHistory create(DtoChatHistoryRequest request, Long userId);
    RestPageableEntity<DtoChatHistory> getAllByUser(Long userId, RestPageableRequest request);
    DtoChatHistory updateTitle(Long id, String newTitle, Long userId);
    void delete(Long id, Long userId);
}
