package com.example.hellorag.chat.application;

import com.example.hellorag.chat.api.ChatRequest;
import com.example.hellorag.chat.api.ChatResponse;
import com.example.hellorag.chat.application.ChatService;
import com.example.hellorag.chat.conversation.ChatConversationRepository;
import com.example.hellorag.chat.retrieval.HybridChunkRetriever;
import com.example.hellorag.chat.retrieval.SourceSnippet;
import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.domain.StoredParentDocumentChunk;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.apache.logging.log4j.core.layout.AbstractStringLayout;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import reactor.core.publisher.Flux;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatServiceTest {

    @Test
    void streamsAnswerDeltasAndPersistsAccumulatedAssistantMessage() {
        ChatClient.Builder chatClientBuilder = mock(ChatClient.Builder.class);
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        ApplicationProperties properties = new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(1400, 450, 100),
                new ApplicationProperties.HybridRetrievalProperties(4, 4, 60),
                null,
                null,
                null
        );
        ChatConversationRepository conversationRepository = mock(ChatConversationRepository.class);
        DocumentChunkRepository documentChunkRepository = mock(DocumentChunkRepository.class);
        HybridChunkRetriever hybridChunkRetriever = mock(HybridChunkRetriever.class);
        when(chatClientBuilder.build()).thenReturn(chatClient);
        ChatService service = new ChatService(
                chatClientBuilder,
                hybridChunkRetriever,
                properties,
                conversationRepository,
                documentChunkRepository
        );

        Document child = new Document("child one", Map.of(
                "documentId", "doc-1",
                "chunkId", "chunk-1",
                "chunkIndex", 0,
                "parentId", "parent-1",
                "parentIndex", 0,
                "childIndex", 0,
                "title", "Install",
                "headingPath", "Guide > Install"
        ));
        when(chatClient.prompt().system(anyString()).user(anyString()).stream().content())
                .thenReturn(Flux.just("Install ", "answer"));
        when(hybridChunkRetriever.retrieve("session-1", "how to install")).thenReturn(List.of(child));
        when(documentChunkRepository.findParentChunksByIds(List.of("parent-1"))).thenReturn(List.of(
                new StoredParentDocumentChunk("parent-1", "doc-1", 0, "Guide > Install", "Install", "full parent context", 19, 1)
        ));
        when(conversationRepository.findMessages("session-1")).thenReturn(List.of());

        service.streamChat(new ChatRequest("session-1", "how to install"));

        verify(conversationRepository, timeout(1000)).appendMessage(
                eq("session-1"),
                eq("assistant"),
                eq("Install answer"),
                org.mockito.ArgumentMatchers.<List<SourceSnippet>>any(),
                org.mockito.ArgumentMatchers.any()
        );
    }

    @Test
    void groupsRetrievedChildrenByParentBeforeBuildingPrompt() {
        ChatClient.Builder chatClientBuilder = mock(ChatClient.Builder.class);
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        ApplicationProperties properties = new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(1400, 450, 100),
                new ApplicationProperties.HybridRetrievalProperties(4, 4, 60),
                null,
                null,
                null
        );
        ChatConversationRepository conversationRepository = mock(ChatConversationRepository.class);
        DocumentChunkRepository documentChunkRepository = mock(DocumentChunkRepository.class);
        HybridChunkRetriever hybridChunkRetriever = mock(HybridChunkRetriever.class);
        when(chatClientBuilder.build()).thenReturn(chatClient);
        ChatService service = new ChatService(
                chatClientBuilder,
                hybridChunkRetriever,
                properties,
                conversationRepository,
                documentChunkRepository
        );

        Document childOne = new Document("child one", Map.of(
                "documentId", "doc-1",
                "chunkId", "chunk-1",
                "chunkIndex", 0,
                "parentId", "parent-1",
                "parentIndex", 0,
                "childIndex", 0,
                "title", "Install",
                "headingPath", "Guide > Install"
        ));
        Document childTwo = new Document("child two", Map.of(
                "documentId", "doc-1",
                "chunkId", "chunk-2",
                "chunkIndex", 1,
                "parentId", "parent-1",
                "parentIndex", 0,
                "childIndex", 1,
                "title", "Install",
                "headingPath", "Guide > Install"
        ));

        when(chatClient.prompt().system(anyString()).user(anyString()).call().content()).thenReturn("Install answer");
        when(hybridChunkRetriever.retrieve(org.mockito.ArgumentMatchers.anyString(), eq("how to install"))).thenReturn(List.of(childOne, childTwo));
        when(documentChunkRepository.findParentChunksByIds(List.of("parent-1"))).thenReturn(List.of(
                new StoredParentDocumentChunk("parent-1", "doc-1", 0, "Guide > Install", "Install", "full parent context", 19, 2)
        ));
        when(conversationRepository.findMessages(anyString())).thenReturn(List.of());

        ChatResponse response = service.chat(new ChatRequest(null, "how to install"));

        assertThat(response.sources()).hasSize(1);
        assertThat(response.sources().get(0).snippet()).contains("child one");
        assertThat(response.sources().get(0).headingPath()).isEqualTo("Guide > Install");
    }

    @Test
    void toleratesMissingParentIndexMetadataWhenParentChunkCannotBeLoaded() {
        ChatClient.Builder chatClientBuilder = mock(ChatClient.Builder.class);
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        ApplicationProperties properties = new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(1400, 450, 100),
                new ApplicationProperties.HybridRetrievalProperties(4, 4, 60),
                null,
                null,
                null
        );
        ChatConversationRepository conversationRepository = mock(ChatConversationRepository.class);
        DocumentChunkRepository documentChunkRepository = mock(DocumentChunkRepository.class);
        HybridChunkRetriever hybridChunkRetriever = mock(HybridChunkRetriever.class);
        when(chatClientBuilder.build()).thenReturn(chatClient);
        ChatService service = new ChatService(
                chatClientBuilder,
                hybridChunkRetriever,
                properties,
                conversationRepository,
                documentChunkRepository
        );

        Document child = new Document("child without parent index", Map.of(
                "documentId", "doc-1",
                "chunkId", "chunk-1",
                "chunkIndex", 0,
                "title", "Install",
                "headingPath", "Guide > Install"
        ));

        when(chatClient.prompt().system(anyString()).user(anyString()).call().content()).thenReturn("Install answer");
        when(hybridChunkRetriever.retrieve(org.mockito.ArgumentMatchers.anyString(), eq("how to install"))).thenReturn(List.of(child));
        when(documentChunkRepository.findParentChunksByIds(List.of("chunk-1"))).thenReturn(List.of());
        when(conversationRepository.findMessages(anyString())).thenReturn(List.of());

        ChatResponse response = service.chat(new ChatRequest(null, "how to install"));

        assertThat(response.sources()).hasSize(1);
        assertThat(response.sources().get(0).parentIndex()).isNull();
        assertThat(response.sources().get(0).chunkId()).isEqualTo("chunk-1");
    }

    @Test
    void logsPipelineStagesForOneChatRequest() {
        ChatClient.Builder chatClientBuilder = mock(ChatClient.Builder.class);
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        ApplicationProperties properties = new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(1400, 450, 100),
                new ApplicationProperties.HybridRetrievalProperties(4, 4, 60),
                null,
                null,
                null
        );
        ChatConversationRepository conversationRepository = mock(ChatConversationRepository.class);
        DocumentChunkRepository documentChunkRepository = mock(DocumentChunkRepository.class);
        HybridChunkRetriever hybridChunkRetriever = mock(HybridChunkRetriever.class);
        when(chatClientBuilder.build()).thenReturn(chatClient);
        ChatService service = new ChatService(
                chatClientBuilder,
                hybridChunkRetriever,
                properties,
                conversationRepository,
                documentChunkRepository
        );

        Document child = new Document("child one", Map.of(
                "documentId", "doc-1",
                "chunkId", "chunk-1",
                "chunkIndex", 0,
                "parentId", "parent-1",
                "parentIndex", 0,
                "childIndex", 0,
                "title", "Install",
                "headingPath", "Guide > Install"
        ));
        when(chatClient.prompt().system(anyString()).user(anyString()).call().content()).thenReturn("Install answer");
        when(hybridChunkRetriever.retrieve("session-1", "how to install")).thenReturn(List.of(child));
        when(documentChunkRepository.findParentChunksByIds(List.of("parent-1"))).thenReturn(List.of(
                new StoredParentDocumentChunk("parent-1", "doc-1", 0, "Guide > Install", "Install", "full parent context", 19, 1)
        ));
        when(conversationRepository.findMessages("session-1")).thenReturn(List.of());

        TestAppender appender = attachAppender(ChatService.class);
        try {
            service.chat(new ChatRequest("session-1", "how to install"));
        } finally {
            detachAppender(ChatService.class, appender);
        }

        assertThat(appender.messages()).anyMatch(message -> message.contains("RAG request started sessionId=session-1"));
        assertThat(appender.messages()).anyMatch(message -> message.contains("Parent context assembly completed sessionId=session-1"));
        assertThat(appender.messages()).anyMatch(message -> message.contains("Prompt assembly completed sessionId=session-1"));
        assertThat(appender.messages()).anyMatch(message -> message.contains("Chat completion completed sessionId=session-1"));
        assertThat(appender.messages()).anyMatch(message -> message.contains("Conversation persistence completed sessionId=session-1"));
    }

    private TestAppender attachAppender(Class<?> target) {
        Logger logger = (Logger) LogManager.getLogger(target);
        TestAppender appender = new TestAppender(target.getSimpleName());
        appender.start();
        logger.addAppender(appender);
        return appender;
    }

    private void detachAppender(Class<?> target, TestAppender appender) {
        Logger logger = (Logger) LogManager.getLogger(target);
        logger.removeAppender(appender);
        appender.stop();
    }

    private static final class TestAppender extends AbstractAppender {
        private final List<String> messages = new ArrayList<>();

        TestAppender(String name) {
            super(name, null, new PlainLayout(), false, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            messages.add(event.getMessage().getFormattedMessage());
        }

        List<String> messages() {
            return messages;
        }
    }

    private static final class PlainLayout extends AbstractStringLayout {
        protected PlainLayout() {
            super(StandardCharsets.UTF_8);
        }

        @Override
        public String toSerializable(LogEvent event) {
            return event.getMessage().getFormattedMessage();
        }
    }
}
