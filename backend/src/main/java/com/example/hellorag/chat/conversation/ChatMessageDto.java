package com.example.hellorag.chat.conversation;

import com.example.hellorag.chat.retrieval.SourceSnippet;
import java.time.Instant;
import java.util.List;

public record ChatMessageDto(
        String role,
        String content,
        Instant createdAt,
        List<SourceSnippet> sources
) {
    public ChatMessageDto(String role, String content, Instant createdAt) {
        this(role, content, createdAt, List.of());
    }

    public ChatMessageDto {
        sources = sources == null ? List.of() : List.copyOf(sources);
    }
}
