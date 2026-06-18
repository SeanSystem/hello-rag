package com.example.hellorag.chat;

import jakarta.validation.constraints.NotBlank;

public record ChatRequest(
        String sessionId,
        @NotBlank(message = "message must not be blank") String message
) {
}

