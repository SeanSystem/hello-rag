package com.example.hellorag.chat;

import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.DocumentChunkRepository;
import com.example.hellorag.document.StoredParentDocumentChunk;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private static final String SYSTEM_PROMPT = """
            You are a helpful RAG knowledge-base assistant.
            Answer in the same language as the user.
            Use the provided context first. If the answer is not in the context, say that the knowledge base does not contain enough information.
            Keep answers concise and cite source titles when useful.
            """;

    private final ChatClient chatClient;
    private final HybridChunkRetriever hybridChunkRetriever;
    private final ApplicationProperties properties;
    private final ChatConversationRepository conversationRepository;
    private final DocumentChunkRepository documentChunkRepository;

    public ChatService(
            ChatClient.Builder chatClientBuilder,
            HybridChunkRetriever hybridChunkRetriever,
            ApplicationProperties properties,
            ChatConversationRepository conversationRepository,
            DocumentChunkRepository documentChunkRepository
    ) {
        this.chatClient = chatClientBuilder.build();
        this.hybridChunkRetriever = hybridChunkRetriever;
        this.properties = properties;
        this.conversationRepository = conversationRepository;
        this.documentChunkRepository = documentChunkRepository;
    }

    public ChatResponse chat(ChatRequest request) {
        long requestStart = System.currentTimeMillis();
        String sessionId = hasText(request.sessionId()) ? request.sessionId() : UUID.randomUUID().toString();
        String userMessage = request.message().trim();
        log.info("RAG request started sessionId={} questionChars={} requestedTopK={}",
                sessionId,
                userMessage.length(),
                properties.topK());

        long searchStart = System.currentTimeMillis();
        List<Document> matches = hybridChunkRetriever.retrieve(sessionId, userMessage);
        log.info("Hybrid search completed sessionId={} matches={} elapsedMs={} topMatches={}",
                sessionId,
                matches.size(),
                System.currentTimeMillis() - searchStart,
                matches.stream()
                        .limit(3)
                        .map(document -> "%s#%s score=%s".formatted(
                                metadataText(document, "title", "Untitled document"),
                                metadataInteger(document, "chunkIndex"),
                                score(document)
                        ))
                        .toList());

        long parentAssemblyStart = System.currentTimeMillis();
        ParentContextBuildResult parentContextBuild = buildParentContexts(matches);
        List<RetrievedParentContext> parentContexts = parentContextBuild.parentContexts();
        log.info("Parent context assembly completed sessionId={} matchedChildren={} parentContexts={} resolvedParents={} elapsedMs={}",
                sessionId,
                matches.size(),
                parentContexts.size(),
                parentContextBuild.resolvedParentCount(),
                System.currentTimeMillis() - parentAssemblyStart);
        List<SourceSnippet> sources = parentContexts.stream()
                .map(this::toSourceSnippet)
                .toList();

        List<ChatMessageDto> history = conversationRepository.findMessages(sessionId);
        String prompt = buildUserPrompt(userMessage, history, parentContexts);
        log.info("Prompt assembly completed sessionId={} historyMessagesIncluded={} parentContexts={} promptChars={}",
                sessionId,
                recentHistoryCount(history),
                parentContexts.size(),
                prompt.length());
        long chatStart = System.currentTimeMillis();
        String answer = chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(prompt)
                .call()
                .content();
        log.info("Chat completion completed sessionId={} elapsedMs={} answerChars={}",
                sessionId,
                System.currentTimeMillis() - chatStart,
                answer == null ? 0 : answer.length());

        Instant userCreatedAt = Instant.now();
        Instant assistantCreatedAt = Instant.now();
        long persistenceStart = System.currentTimeMillis();
        conversationRepository.upsertSession(sessionId, userMessage, assistantCreatedAt);
        conversationRepository.appendMessage(sessionId, "user", userMessage, userCreatedAt);
        conversationRepository.appendMessage(sessionId, "assistant", answer, sources, assistantCreatedAt);
        log.info("Conversation persistence completed sessionId={} sources={} elapsedMs={}",
                sessionId,
                sources.size(),
                System.currentTimeMillis() - persistenceStart);
        log.info("RAG request completed sessionId={} totalElapsedMs={}",
                sessionId,
                System.currentTimeMillis() - requestStart);

        return new ChatResponse(sessionId, answer, sources);
    }

    public List<ChatMessageDto> history(String sessionId) {
        return conversationRepository.findMessages(sessionId).stream()
                .sorted(Comparator.comparing(ChatMessageDto::createdAt))
                .toList();
    }

    public List<ChatSessionDto> sessions() {
        return conversationRepository.findAllSessions();
    }

    private String buildUserPrompt(String question, List<ChatMessageDto> history, List<RetrievedParentContext> parentContexts) {
        return """
                Conversation history:
                %s

                Knowledge-base context:
                %s

                User question:
                %s
                """.formatted(renderHistory(history), renderContext(parentContexts), question);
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

    private String renderContext(List<RetrievedParentContext> parentContexts) {
        if (parentContexts.isEmpty()) {
            return "(no matching documents)";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < parentContexts.size(); i++) {
            RetrievedParentContext parentContext = parentContexts.get(i);
            builder.append("[Source ").append(i + 1).append("] ")
                    .append(parentContext.title())
                    .append("\nMatched child snippets:\n");
            for (String snippet : parentContext.childSnippets()) {
                builder.append("- ").append(snippet).append("\n");
            }
            builder.append("\nParent context:\n")
                    .append(parentContext.parentContent())
                    .append("\n\n");
        }
        return builder.toString().trim();
    }

    private ParentContextBuildResult buildParentContexts(List<Document> matches) {
        Map<String, List<Document>> matchesByParentId = new LinkedHashMap<>();
        for (Document match : matches) {
            String parentId = metadataText(match, "parentId", "");
            if (parentId.isBlank()) {
                parentId = metadataText(match, "chunkId", "");
            }
            matchesByParentId.computeIfAbsent(parentId, ignored -> new ArrayList<>()).add(match);
        }

        List<String> parentIds = matchesByParentId.keySet().stream()
                .filter(parentId -> !parentId.isBlank())
                .toList();
        Map<String, StoredParentDocumentChunk> parentById = documentChunkRepository.findParentChunksByIds(parentIds).stream()
                .collect(LinkedHashMap::new, (map, parent) -> map.put(parent.id(), parent), Map::putAll);

        List<RetrievedParentContext> parentContexts = new ArrayList<>();
        int resolvedParentCount = 0;
        for (Map.Entry<String, List<Document>> entry : matchesByParentId.entrySet()) {
            Document first = entry.getValue().get(0);
            StoredParentDocumentChunk parent = parentById.get(entry.getKey());
            if (parent != null) {
                resolvedParentCount++;
            }
            String parentContent = parent == null ? first.getText() : parent.content();
            Integer parentIndex = parent == null ? metadataInteger(first, "parentIndex") : Integer.valueOf(parent.parentIndex());
            String title = parent == null ? metadataText(first, "title", "Untitled document") : parent.title();
            String headingPath = parent == null ? metadataText(first, "headingPath", title) : parent.headingPath();
            parentContexts.add(new RetrievedParentContext(
                    metadataText(first, "documentId", ""),
                    entry.getKey(),
                    parentIndex,
                    title,
                    headingPath,
                    parentContent,
                    entry.getValue().stream()
                            .map(Document::getText)
                            .toList(),
                    entry.getValue()
            ));
        }
        return new ParentContextBuildResult(parentContexts, resolvedParentCount);
    }

    private int recentHistoryCount(List<ChatMessageDto> history) {
        return Math.min(history.size(), properties.maxHistoryMessages());
    }

    private SourceSnippet toSourceSnippet(RetrievedParentContext parentContext) {
        Document first = parentContext.matches().get(0);
        return new SourceSnippet(
                parentContext.documentId(),
                parentContext.parentId(),
                metadataText(first, "chunkId", ""),
                parentContext.parentIndex(),
                metadataInteger(first, "chunkIndex"),
                metadataInteger(first, "childIndex"),
                parentContext.title(),
                parentContext.headingPath(),
                abbreviate(parentContext.childSnippets().get(0), 420),
                score(first)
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

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private record RetrievedParentContext(
            String documentId,
            String parentId,
            Integer parentIndex,
            String title,
            String headingPath,
            String parentContent,
            List<String> childSnippets,
            List<Document> matches
    ) {
    }

    private record ParentContextBuildResult(
            List<RetrievedParentContext> parentContexts,
            int resolvedParentCount
    ) {
    }
}
