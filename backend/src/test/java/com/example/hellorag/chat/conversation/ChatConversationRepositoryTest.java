package com.example.hellorag.chat.conversation;

import com.example.hellorag.chat.conversation.ChatConversationRepository;
import com.example.hellorag.chat.conversation.ChatMessageDto;
import com.example.hellorag.chat.conversation.ChatSessionDto;
import com.example.hellorag.chat.retrieval.SourceSnippet;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import static org.assertj.core.api.Assertions.assertThat;

@JdbcTest
@Import(ChatConversationRepository.class)
class ChatConversationRepositoryTest {

    @Autowired
    private ChatConversationRepository repository;

    @Test
    void savesSessionsAndMessages() {
        Instant first = Instant.parse("2026-06-19T09:00:00Z");
        Instant second = Instant.parse("2026-06-19T09:01:00Z");

        repository.upsertSession("session-1", "第一轮问题", first);
        repository.appendMessage("session-1", "user", "第一轮问题", first);
        repository.appendMessage("session-1", "assistant", "第一轮回答", second);
        repository.upsertSession("session-2", "另一个问题", second);

        assertThat(repository.findAllSessions())
                .extracting(ChatSessionDto::sessionId)
                .containsExactly("session-2", "session-1");
        assertThat(repository.findMessages("session-1"))
                .containsExactly(
                        new ChatMessageDto("user", "第一轮问题", first, List.of()),
                        new ChatMessageDto("assistant", "第一轮回答", second, List.of())
                );
    }

    @Test
    void keepsOriginalTitleWhenSessionIsUpdated() {
        Instant first = Instant.parse("2026-06-19T09:00:00Z");
        Instant second = Instant.parse("2026-06-19T09:02:00Z");

        repository.upsertSession("session-1", "第一轮问题", first);
        repository.upsertSession("session-1", "第二轮问题", second);

        List<ChatSessionDto> sessions = repository.findAllSessions();

        assertThat(sessions).hasSize(1);
        assertThat(sessions.get(0).title()).isEqualTo("第一轮问题");
        assertThat(sessions.get(0).updatedAt()).isEqualTo(second);
    }

    @Test
    void persistsAssistantMessageSourcesSeparatelyFromContent() {
        Instant first = Instant.parse("2026-06-19T09:00:00Z");
        Instant second = Instant.parse("2026-06-19T09:01:00Z");
        List<SourceSnippet> sources = List.of(new SourceSnippet(
                "document-1",
                "parent-1",
                "chunk-1",
                0,
                2,
                0,
                "技术方案.pdf",
                "技术方案 > 方案设计",
                "这里是命中的切块内容",
                0.86
        ));

        repository.upsertSession("session-1", "问题", first);
        repository.appendMessage("session-1", "user", "问题", first);
        repository.appendMessage("session-1", "assistant", "回答正文", sources, second);

        List<ChatMessageDto> messages = repository.findMessages("session-1");

        assertThat(messages.get(1).content()).isEqualTo("回答正文");
        assertThat(messages.get(1).sources()).containsExactlyElementsOf(sources);
    }
}
