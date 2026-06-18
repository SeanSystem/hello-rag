package com.example.hellorag.chat;

import java.time.Instant;

public record ChatMessageDto(
        String role,
        String content,
        Instant createdAt
) {
}

