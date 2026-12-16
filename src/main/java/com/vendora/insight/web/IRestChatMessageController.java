package com.vendora.insight.web;

import com.vendora.insight.dto.DtoChatMessageRequest;
import com.vendora.insight.dto.DtoChatMessageResponse;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

public interface IRestChatMessageController {

    RootEntity<List<DtoChatMessageResponse>> saveMessages(Long historyId, List<DtoChatMessageRequest> requests, UserDetails userDetails);

    RootEntity<List<DtoChatMessageResponse>> getMessages(Long historyId, UserDetails userDetails);
}
