package com.vendora.insight.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.insight.dto.DtoChatMessageRequest;
import com.vendora.insight.dto.DtoChatMessageResponse;
import com.vendora.insight.IChatMessageService;
import com.vendora.shared.utils.RootEntity;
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

}
