package com.example.hellorag.chat.conversation;

import java.time.Instant;

public record ChatSessionDto(
        String sessionId,
        String title,
        Instant createdAt,
        Instant updatedAt
) {
}
