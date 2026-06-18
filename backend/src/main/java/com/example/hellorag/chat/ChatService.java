package com.example.hellorag.chat;

import com.example.hellorag.config.ApplicationProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ChatService {

    private static final String SYSTEM_PROMPT = """
            You are a helpful RAG knowledge-base assistant.
            Answer in the same language as the user.
            Use the provided context first. If the answer is not in the context, say that the knowledge base does not contain enough information.
            Keep answers concise and cite source titles when useful.
            """;

    private final ChatClient chatClient;
    private final VectorStore vectorStore;
    private final ApplicationProperties properties;
    private final Map<String, List<ChatMessageDto>> conversations = new ConcurrentHashMap<>();

    public ChatService(ChatClient.Builder chatClientBuilder, VectorStore vectorStore, ApplicationProperties properties) {
        this.chatClient = chatClientBuilder.build();
        this.vectorStore = vectorStore;
        this.properties = properties;
    }

    public ChatResponse chat(ChatRequest request) {
        String sessionId = hasText(request.sessionId()) ? request.sessionId() : UUID.randomUUID().toString();
        String userMessage = request.message().trim();

        List<Document> matches = vectorStore.similaritySearch(SearchRequest.builder()
                .query(userMessage)
                .topK(properties.topK())
                .build());

        List<SourceSnippet> sources = matches.stream()
                .map(this::toSourceSnippet)
                .toList();

        List<ChatMessageDto> history = conversations.computeIfAbsent(sessionId, ignored -> new ArrayList<>());
        String answer = chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(buildUserPrompt(userMessage, history, matches))
                .call()
                .content();

        history.add(new ChatMessageDto("user", userMessage, Instant.now()));
        history.add(new ChatMessageDto("assistant", answer, Instant.now()));
        trimHistory(history);

        return new ChatResponse(sessionId, answer, sources);
    }

    public List<ChatMessageDto> history(String sessionId) {
        return conversations.getOrDefault(sessionId, List.of()).stream()
                .sorted(Comparator.comparing(ChatMessageDto::createdAt))
                .toList();
    }

    private String buildUserPrompt(String question, List<ChatMessageDto> history, List<Document> matches) {
        return """
                Conversation history:
                %s

                Knowledge-base context:
                %s

                User question:
                %s
                """.formatted(renderHistory(history), renderContext(matches), question);
    }

    private String renderHistory(List<ChatMessageDto> history) {
        int start = Math.max(0, history.size() - properties.maxHistoryMessages());
        List<ChatMessageDto> recent = history.subList(start, history.size());
        if (recent.isEmpty()) {
            return "(none)";
        }
        StringBuilder builder = new StringBuilder();
        for (ChatMessageDto message : recent) {
            builder.append(message.role()).append(": ").append(message.content()).append("\n");
        }
        return builder.toString().trim();
    }

    private String renderContext(List<Document> matches) {
        if (matches.isEmpty()) {
            return "(no matching documents)";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < matches.size(); i++) {
            Document document = matches.get(i);
            builder.append("[Source ").append(i + 1).append("] ")
                    .append(metadataText(document, "title", "Untitled document"))
                    .append("\n")
                    .append(document.getText())
                    .append("\n\n");
        }
        return builder.toString().trim();
    }

    private SourceSnippet toSourceSnippet(Document document) {
        return new SourceSnippet(
                metadataText(document, "documentId", ""),
                metadataText(document, "chunkId", ""),
                metadataInteger(document, "chunkIndex"),
                metadataText(document, "title", "Untitled document"),
                abbreviate(document.getText(), 420),
                score(document)
        );
    }

    private Double score(Document document) {
        Object value = document.getMetadata().get("score");
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return null;
    }

    private String metadataText(Document document, String key, String fallback) {
        Object value = document.getMetadata().get(key);
        return value == null ? fallback : value.toString();
    }

    private Integer metadataInteger(Document document, String key) {
        Object value = document.getMetadata().get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String abbreviate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength).trim() + "...";
    }

    private void trimHistory(List<ChatMessageDto> history) {
        int max = properties.maxHistoryMessages();
        while (history.size() > max) {
            history.remove(0);
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
