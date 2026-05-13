package com.vendora.services.impl;

import com.vendora.dto.request.DtoChatMessageRequest;
import com.vendora.dto.response.DtoChatMessageResponse;
import com.vendora.entities.ChatHistory;
import com.vendora.entities.ChatMessage;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.repositories.ChatHistoryRepository;
import com.vendora.repositories.ChatMessageRepository;
import com.vendora.services.IChatMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatMessageServiceImpl implements IChatMessageService {

    private final ChatMessageRepository chatMessageRepository;
    private final ChatHistoryRepository chatHistoryRepository;

    @Override
    @Transactional
    public List<DtoChatMessageResponse> saveMessages(Long historyId, List<DtoChatMessageRequest> requests, Long userId) {
        ChatHistory history = getVerifiedHistory(historyId, userId);

        chatMessageRepository.deleteByChatHistoryId(historyId);

        List<ChatMessage> entities = requests.stream().map(req -> {
            ChatMessage msg = new ChatMessage();
            msg.setChatHistory(history);
            msg.setRole(req.getRole());
            msg.setContent(req.getContent());
            msg.setSqlQuery(req.getSqlQuery());
            msg.setQueryTimeMs(req.getQueryTimeMs());
            msg.setTimestamp(parseTimestamp(req.getTimestamp()));
            return msg;
        }).toList();

        return chatMessageRepository.saveAll(entities).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    public List<DtoChatMessageResponse> getMessages(Long historyId, Long userId) {
        getVerifiedHistory(historyId, userId);
        return chatMessageRepository.findByChatHistoryIdOrderByTimestampAsc(historyId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public void deleteByHistoryId(Long historyId) {
        chatMessageRepository.deleteByChatHistoryId(historyId);
    }

    private ChatHistory getVerifiedHistory(Long historyId, Long userId) {
        ChatHistory history = chatHistoryRepository.findById(historyId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.CHAT_NOT_FOUND, historyId.toString())));
        if (!history.getUserId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, userId.toString()));
        }
        return history;
    }

    private DtoChatMessageResponse toResponse(ChatMessage msg) {
        return new DtoChatMessageResponse(
                msg.getId(),
                msg.getRole(),
                msg.getContent(),
                msg.getSqlQuery(),
                msg.getQueryTimeMs(),
                msg.getTimestamp()
        );
    }

    private LocalDateTime parseTimestamp(String ts) {
        if (ts == null || ts.isBlank()) return LocalDateTime.now();
        try {
            return OffsetDateTime.parse(ts).toLocalDateTime();
        } catch (Exception ignored) {}
        try {
            return LocalDateTime.parse(ts, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (Exception ignored) {}
        return LocalDateTime.now();
    }
}
