package com.example.hellorag.chat.conversation;

import com.example.hellorag.chat.retrieval.SourceSnippet;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ChatConversationRepository {

    private static final TypeReference<List<SourceSnippet>> SOURCE_LIST_TYPE = new TypeReference<>() {
    };

    private final JdbcClient jdbcClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ChatConversationRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<ChatSessionDto> findAllSessions() {
        return jdbcClient.sql("""
                        SELECT session_id, title, created_at, updated_at
                        FROM rag_chat_sessions
                        ORDER BY updated_at DESC
                        """)
                .query((rs, rowNum) -> new ChatSessionDto(
                        rs.getString("session_id"),
                        rs.getString("title"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant()
                ))
                .list();
    }

    public List<ChatMessageDto> findMessages(String sessionId) {
        return jdbcClient.sql("""
                        SELECT role, content, sources_json, created_at
                        FROM rag_chat_messages
                        WHERE session_id = :sessionId
                        ORDER BY created_at ASC, id ASC
                        """)
                .param("sessionId", sessionId)
                .query((rs, rowNum) -> new ChatMessageDto(
                        rs.getString("role"),
                        rs.getString("content"),
                        rs.getTimestamp("created_at").toInstant(),
                        readSources(rs.getString("sources_json"))
                ))
                .list();
    }

    @Transactional
    public void upsertSession(String sessionId, String title, Instant now) {
        int updated = jdbcClient.sql("""
                        UPDATE rag_chat_sessions
                        SET updated_at = :updatedAt
                        WHERE session_id = :sessionId
                        """)
                .param("sessionId", sessionId)
                .param("updatedAt", Timestamp.from(now))
                .update();

        if (updated == 0) {
            jdbcClient.sql("""
                            INSERT INTO rag_chat_sessions (
                                session_id, title, created_at, updated_at
                            )
                            VALUES (:sessionId, :title, :createdAt, :updatedAt)
                            """)
                    .param("sessionId", sessionId)
                    .param("title", title)
                    .param("createdAt", Timestamp.from(now))
                    .param("updatedAt", Timestamp.from(now))
                    .update();
        }
    }

    public void appendMessage(String sessionId, String role, String content, Instant createdAt) {
        appendMessage(sessionId, role, content, List.of(), createdAt);
    }

    public void appendMessage(String sessionId, String role, String content, List<SourceSnippet> sources, Instant createdAt) {
        jdbcClient.sql("""
                        INSERT INTO rag_chat_messages (
                            session_id, role, content, sources_json, created_at
                        )
                        VALUES (:sessionId, :role, :content, :sourcesJson, :createdAt)
                        """)
                .param("sessionId", sessionId)
                .param("role", role)
                .param("content", content)
                .param("sourcesJson", writeSources(sources))
                .param("createdAt", Timestamp.from(createdAt))
                .update();
    }

    private String writeSources(List<SourceSnippet> sources) {
        List<SourceSnippet> safeSources = sources == null ? List.of() : sources;
        if (safeSources.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(safeSources);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Failed to serialize chat message sources", ex);
        }
    }

    private List<SourceSnippet> readSources(String sourcesJson) {
        if (sourcesJson == null || sourcesJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(sourcesJson, SOURCE_LIST_TYPE);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize chat message sources", ex);
        }
    }
}
