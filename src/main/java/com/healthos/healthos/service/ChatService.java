package com.healthos.healthos.service;

import com.healthos.healthos.config.HealthosProperties;
import com.healthos.healthos.dto.ChatMessageResponse;
import com.healthos.healthos.dto.MedicineResponse;
import com.healthos.healthos.entity.ChatMessage;
import com.healthos.healthos.repository.ChatMessageRepository;
import com.healthos.healthos.service.HealthSnapshot.Snapshot;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class ChatService {

    private final ChatMessageRepository chatMessageRepository;
    private final HealthSnapshot healthSnapshot;
    private final LocalAssistant localAssistant;
    private final ExaService exaService;
    private final GeminiService geminiService;
    private final CurrentUserService currentUserService;
    private final HealthosProperties properties;

    public ChatService(
            ChatMessageRepository chatMessageRepository,
            HealthSnapshot healthSnapshot,
            LocalAssistant localAssistant,
            ExaService exaService,
            GeminiService geminiService,
            CurrentUserService currentUserService,
            HealthosProperties properties
    ) {
        this.chatMessageRepository = chatMessageRepository;
        this.healthSnapshot = healthSnapshot;
        this.localAssistant = localAssistant;
        this.exaService = exaService;
        this.geminiService = geminiService;
        this.currentUserService = currentUserService;
        this.properties = properties;
    }

    /** Not transactional: the AI calls can take seconds and must not hold a database connection. */
    public ChatMessageResponse chat(String message) {
        Long userId = currentUserService.id();
        String conversation = recentConversation(userId);
        save(userId, "USER", message, "USER");

        // Emergencies never wait for, or depend on, an AI provider.
        Optional<String> urgent = localAssistant.urgent(message);
        if (urgent.isPresent()) {
            return toResponse(save(userId, "ASSISTANT", urgent.get(), "SAFETY"));
        }

        Snapshot snapshot = healthSnapshot.take();
        urgent = localAssistant.urgent(message, snapshot.medicines().stream().map(MedicineResponse::name).toList());
        if (urgent.isPresent()) {
            return toResponse(save(userId, "ASSISTANT", urgent.get(), "SAFETY"));
        }
        String prompt = """
                The user asked: %s
                Earlier in this conversation:
                %s
                What the user has logged in the app:
                %s
                Search and answer from public sources if useful. Treat the web as unverified background, not clinical evidence.
                Return JSON: {"reply": string}
                If the message describes an emergency, an overdose or thoughts of suicide, in any language, the reply is only: call the local
                emergency number now, in the language of the message.
                Answer the question, then give one clear next step in everyday language. Do not diagnose or change prescribed treatment.
                """.formatted(message, conversation.isBlank() ? "(nothing)" : conversation, localAssistant.describe(snapshot));

        String reply = exaService.chatReply(prompt);
        String source = "EXA";
        if (reply == null || reply.isBlank()) {
            reply = geminiService.generateJson(prompt, null, null)
                    .map((JsonNode node) -> node.path("reply").asText("")).orElse("");
            source = "GEMINI";
        }
        if (reply.isBlank()) {
            reply = localAssistant.answer(message, snapshot);
            source = "LOCAL_FALLBACK";
        }
        return toResponse(save(userId, "ASSISTANT", reply, source));
    }

    @Transactional
    public void clear() {
        chatMessageRepository.deleteByUserId(currentUserService.id());
    }

    private String recentConversation(Long userId) {
        StringBuilder text = new StringBuilder();
        for (ChatMessage item : chatMessageRepository.findTop8ByUserIdOrderByCreatedAtDesc(userId).reversed()) {
            text.append(item.getRole()).append(": ").append(item.getContent()).append('\n');
        }
        return text.toString();
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> history() {
        return chatMessageRepository.findByUserIdOrderByCreatedAtAsc(currentUserService.id())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public ChatMessageResponse toResponse(ChatMessage message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getRole(),
                message.getContent(),
                message.getSource(),
                "LOCAL_FALLBACK".equals(message.getSource()),
                message.getCreatedAt(),
                properties.disclaimer()
        );
    }

    private ChatMessage save(Long userId, String role, String content, String source) {
        ChatMessage message = new ChatMessage();
        message.setUserId(userId);
        message.setRole(role);
        message.setContent(content);
        message.setSource(source);
        message.setCreatedAt(Instant.now());
        return chatMessageRepository.save(message);
    }
}
