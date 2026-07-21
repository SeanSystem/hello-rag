package com.example.hellorag.chat.api;

import com.example.hellorag.chat.api.ChatController;
import com.example.hellorag.chat.api.ChatRequest;
import com.example.hellorag.chat.api.ChatStreamEvent;
import com.example.hellorag.chat.application.ChatService;
import com.example.hellorag.chat.conversation.ChatMessageDto;
import com.example.hellorag.chat.conversation.ChatSessionDto;
import com.example.hellorag.chat.retrieval.SourceSnippet;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChatController.class)
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatService chatService;

    @Test
    void startsStreamingChatResponse() throws Exception {
        SseEmitter emitter = new SseEmitter();
        when(chatService.streamChat(any(ChatRequest.class))).thenReturn(emitter);

        MvcResult result = mockMvc.perform(post("/api/chat/stream")
                        .contentType("application/json")
                        .content("""
                                {
                                  "sessionId": "session-1",
                                  "message": "介绍一下文档"
                                }
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();

        CompletableFuture.runAsync(() -> {
            try {
                emitter.send(SseEmitter.event().name("done").data(new ChatStreamEvent.Done("session-1")));
                emitter.complete();
            } catch (Exception ex) {
                emitter.completeWithError(ex);
            }
        });

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/event-stream"));

        verify(chatService).streamChat(new ChatRequest("session-1", "介绍一下文档"));
    }

    @Test
    void listsPersistedConversations() throws Exception {
        when(chatService.sessions()).thenReturn(List.of(new ChatSessionDto(
                "session-1",
                "第一轮问题",
                Instant.parse("2026-06-19T09:00:00Z"),
                Instant.parse("2026-06-19T09:01:00Z")
        )));

        mockMvc.perform(get("/api/conversations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].sessionId").value("session-1"))
                .andExpect(jsonPath("$[0].title").value("第一轮问题"));
    }

    @Test
    void returnsPersistedConversationMessages() throws Exception {
        when(chatService.history("session-1")).thenReturn(List.of(
                new ChatMessageDto("user", "问题", Instant.parse("2026-06-19T09:00:00Z")),
                new ChatMessageDto(
                        "assistant",
                        "回答",
                        Instant.parse("2026-06-19T09:01:00Z"),
                        List.of(new SourceSnippet(
                                "document-1",
                                "parent-1",
                                "chunk-1",
                                0,
                                0,
                                0,
                                "资料.pdf",
                                "资料 > 章节",
                                "命中的切块",
                                0.91
                        ))
                )
        ));

        mockMvc.perform(get("/api/conversations/session-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].role").value("user"))
                .andExpect(jsonPath("$[0].sources", hasSize(0)))
                .andExpect(jsonPath("$[1].content").value("回答"))
                .andExpect(jsonPath("$[1].sources", hasSize(1)))
                .andExpect(jsonPath("$[1].sources[0].title").value("资料.pdf"))
                .andExpect(jsonPath("$[1].sources[0].snippet").value("命中的切块"));
    }
}
