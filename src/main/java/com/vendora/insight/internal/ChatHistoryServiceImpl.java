package com.vendora.insight.internal;

import com.vendora.insight.dto.DtoChatHistoryRequest;
import com.vendora.insight.dto.DtoChatHistory;
import com.vendora.insight.domain.ChatHistory;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.insight.IChatHistoryService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatHistoryServiceImpl implements IChatHistoryService {

    private final ChatHistoryRepository repository;
    private final ChatHistoryMapper chatHistoryMapper;
    private final ChatMessageRepository chatMessageRepository;

    @Override
    @Transactional
    public DtoChatHistory create(DtoChatHistoryRequest request, Long userId) {
        ChatHistory entity = new ChatHistory();
        entity.setTitle(request.getTitle());
        entity.setInitialQuery(request.getInitialQuery());
        entity.setUserId(userId);
        ChatHistory saved = repository.save(entity);
        return chatHistoryMapper.toDto(saved);
    }

    @Override
    public RestPageableEntity<DtoChatHistory> getAllByUser(Long userId, RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<ChatHistory> chatHistoryPage = repository.findByUserIdOrderByCreatedAtDesc(userId, pageable);

        List<DtoChatHistory> dtoList = chatHistoryPage.getContent().stream()
                .map(chatHistoryMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(chatHistoryPage, dtoList);
    }

    @Override
    @Transactional
    public DtoChatHistory updateTitle(Long id, String newTitle, Long userId) {
        ChatHistory entity = repository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.CHAT_NOT_FOUND, id.toString())));
        if (!entity.getUserId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, userId.toString()));
        }
        entity.setTitle(newTitle);
        ChatHistory updated = repository.save(entity);
        return chatHistoryMapper.toDto(updated);
    }

    @Override
    @Transactional
    public void delete(Long id, Long userId) {
        ChatHistory entity = repository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.CHAT_NOT_FOUND, id.toString())));
        if (!entity.getUserId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, userId.toString()));
        }
        chatMessageRepository.deleteByChatHistoryId(id);
        repository.delete(entity);
    }

}
