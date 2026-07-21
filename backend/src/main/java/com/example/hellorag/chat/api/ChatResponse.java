package com.example.hellorag.chat.api;

import com.example.hellorag.chat.retrieval.SourceSnippet;
import java.util.List;

public record ChatResponse(
        String sessionId,
        String answer,
        List<SourceSnippet> sources
) {
}

