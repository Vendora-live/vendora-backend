package com.vendora.controllers.impl;

import com.vendora.controllers.IRestChatMessageController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoChatMessageRequest;
import com.vendora.dto.response.DtoChatMessageResponse;
import com.vendora.entities.User;
import com.vendora.services.IChatMessageService;
import com.vendora.utils.RootEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/chat-histories/{historyId}/messages")
@RequiredArgsConstructor
public class RestChatMessageControllerImpl extends RestBaseController implements IRestChatMessageController {

    private final IChatMessageService chatMessageService;

    @PostMapping
    @Override
    public RootEntity<List<DtoChatMessageResponse>> saveMessages(
            @PathVariable Long historyId,
            @RequestBody List<DtoChatMessageRequest> requests,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(chatMessageService.saveMessages(historyId, requests, getUserIdByToken(userDetails)));
    }

    @GetMapping
    @Override
    public RootEntity<List<DtoChatMessageResponse>> getMessages(
            @PathVariable Long historyId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(chatMessageService.getMessages(historyId, getUserIdByToken(userDetails)));
    }

    private Long getUserIdByToken(UserDetails userDetails) {
        return ((User) userDetails).getId();
    }
}
