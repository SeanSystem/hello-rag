package com.example.hellorag.chat.api;

import com.example.hellorag.chat.retrieval.SourceSnippet;
import java.util.List;

public final class ChatStreamEvent {

    private ChatStreamEvent() {
    }

    public record Metadata(String sessionId, List<SourceSnippet> sources) {
    }

    public record Delta(String content) {
    }

    public record Done(String sessionId) {
    }

    public record Error(String message) {
    }
}
