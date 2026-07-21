package com.example.hellorag.chat.api;

import com.example.hellorag.chat.application.ChatService;
import com.example.hellorag.chat.conversation.ChatMessageDto;
import com.example.hellorag.chat.conversation.ChatSessionDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return chatService.chat(request);
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamChat(@Valid @RequestBody ChatRequest request) {
        return chatService.streamChat(request);
    }

    @GetMapping("/conversations")
    public List<ChatSessionDto> sessions() {
        return chatService.sessions();
    }

    @GetMapping("/conversations/{sessionId}")
    public List<ChatMessageDto> history(@PathVariable @NotBlank String sessionId) {
        return chatService.history(sessionId);
    }
}
