package com.vendora.insight.internal;

import com.vendora.insight.domain.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findByChatHistoryIdOrderByTimestampAsc(Long historyId);

    @Transactional
    void deleteByChatHistoryId(Long historyId);
}
