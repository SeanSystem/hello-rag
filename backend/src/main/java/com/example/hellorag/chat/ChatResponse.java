package com.example.hellorag.chat;

import java.util.List;

public record ChatResponse(
        String sessionId,
        String answer,
        List<SourceSnippet> sources
) {
}

