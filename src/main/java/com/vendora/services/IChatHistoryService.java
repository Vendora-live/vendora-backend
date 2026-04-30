package com.vendora.services;

import com.vendora.dto.request.DtoChatHistoryRequest;
import com.vendora.dto.response.DtoChatHistory;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface IChatHistoryService {
    DtoChatHistory create(DtoChatHistoryRequest request, Long userId);
    RestPageableEntity<DtoChatHistory> getAllByUser(Long userId, RestPageableRequest request);
    DtoChatHistory updateTitle(Long id, String newTitle, Long userId);
    void delete(Long id, Long userId);
}
