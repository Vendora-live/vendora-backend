package com.vendora.controllers;

import com.vendora.dto.request.DtoChatHistoryRequest;
import com.vendora.dto.response.DtoChatHistory;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Map;

public interface IRestChatHistoryController {

    RootEntity<DtoChatHistory> create(DtoChatHistoryRequest request, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoChatHistory>> getAll(UserDetails userDetails, RestPageableRequest request);

    RootEntity<DtoChatHistory> updateTitle(Long id, Map<String, String> body, UserDetails userDetails);

    RootEntity<Void> delete(Long id, UserDetails userDetails);
}
