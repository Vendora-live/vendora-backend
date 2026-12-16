package com.vendora.insight.web;

import com.vendora.insight.dto.DtoChatHistoryRequest;
import com.vendora.insight.dto.DtoChatHistory;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Map;

public interface IRestChatHistoryController {

    RootEntity<DtoChatHistory> create(DtoChatHistoryRequest request, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoChatHistory>> getAll(UserDetails userDetails, RestPageableRequest request);

    RootEntity<DtoChatHistory> updateTitle(Long id, Map<String, String> body, UserDetails userDetails);

    RootEntity<Void> delete(Long id, UserDetails userDetails);
}
