package com.vendora.controllers;

import com.vendora.dto.request.DtoChatMessageRequest;
import com.vendora.dto.response.DtoChatMessageResponse;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

public interface IRestChatMessageController {

    RootEntity<List<DtoChatMessageResponse>> saveMessages(Long historyId, List<DtoChatMessageRequest> requests, UserDetails userDetails);

    RootEntity<List<DtoChatMessageResponse>> getMessages(Long historyId, UserDetails userDetails);
}
