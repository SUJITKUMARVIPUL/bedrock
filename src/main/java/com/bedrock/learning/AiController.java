package com.bedrock.learning;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final ChatClient chatClient;
    private final AiCacheRepository cacheRepository;
    private final String modelId;
    private final String accessPin;

    public AiController(
            ChatClient.Builder builder,
            AiCacheRepository cacheRepository,
            @Value("${spring.ai.bedrock.converse.chat.model:global.amazon.ergo-1.0}") String modelId,
            @Value("${app.access-pin:}") String accessPin) {
        this.chatClient = builder
                .defaultSystem(
                        "You are an expert Java & Spring Boot backend engineer. "
                                + "Always format answers in clean Markdown with fenced code blocks (```java, ```sql, ```xml, ```bash) "
                                + "and concise, production-ready explanations.")
                .build();
        this.cacheRepository = cacheRepository;
        this.modelId = modelId;
        this.accessPin = accessPin == null ? "" : accessPin.trim();
    }

    public record ChatRequest(String prompt, boolean bypassCache) {}

    public record ChatApiResponse(
            Long id,
            String source,
            String model,
            String prompt,
            String response,
            String reasoning,
            Integer promptTokens,
            Integer completionTokens,
            LocalDateTime createdAt) {}

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatApiResponse> chat(
            @RequestBody ChatRequest request,
            @RequestHeader(value = "X-API-PIN", required = false) String pin) {
        if (!isAuthorized(pin)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ChatApiResponse(
                    null,
                    "OFFLINE_ERROR",
                    modelId,
                    request != null && request.prompt() != null ? request.prompt().trim() : "",
                    "**Access PIN required:** Enter your PIN in the top bar to access cached or live responses.",
                    null,
                    0,
                    0,
                    LocalDateTime.now()));
        }

        if (request == null || request.prompt() == null || request.prompt().isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        String rawPrompt = request.prompt().trim();
        String normalized = rawPrompt.replaceAll("\\s+", " ").toLowerCase();
        String hash = sha256(normalized);

        Optional<AiCacheEntry> existing = cacheRepository.findByPromptHash(hash);
        if (!request.bypassCache() && existing.isPresent()) {
            return ResponseEntity.ok(toResponse(existing.get(), "LOCAL_CACHE"));
        }

        try {
            ChatResponse chatResponse = chatClient.prompt()
                    .user(rawPrompt)
                    .call()
                    .chatResponse();

            AssistantMessage output = (chatResponse != null && chatResponse.getResult() != null)
                    ? chatResponse.getResult().getOutput()
                    : null;

            String answer = (output != null && output.getText() != null) ? output.getText() : "";
            String reasoning = extractReasoning(output);

            Usage usage = (chatResponse != null && chatResponse.getMetadata() != null)
                    ? chatResponse.getMetadata().getUsage()
                    : null;
            Integer inTokens = usage != null ? usage.getPromptTokens() : 0;
            Integer outTokens = usage != null ? usage.getCompletionTokens() : 0;

            AiCacheEntry saved;
            if (existing.isPresent()) {
                AiCacheEntry entry = existing.get();
                entry.updateResponse(answer, reasoning, modelId, inTokens, outTokens);
                saved = cacheRepository.save(entry);
            } else {
                String preview = rawPrompt.length() > 240 ? rawPrompt.substring(0, 240) : rawPrompt;
                saved = cacheRepository.save(new AiCacheEntry(
                        hash, preview, rawPrompt, answer, reasoning, modelId, inTokens, outTokens));
            }

            return ResponseEntity.ok(toResponse(saved, "AWS_BEDROCK"));
        } catch (Exception ex) {
            return ResponseEntity.ok(new ChatApiResponse(
                    null,
                    "OFFLINE_ERROR",
                    modelId,
                    rawPrompt,
                    "**Could not reach AWS Bedrock:** `" + ex.getMessage() + "`\n\n"
                            + "Your previously saved prompts remain searchable in the left sidebar.",
                    null,
                    0,
                    0,
                    LocalDateTime.now()));
        }
    }

    @GetMapping("/history")
    public ResponseEntity<List<ChatApiResponse>> history(
            @RequestParam(required = false) String keyword,
            @RequestHeader(value = "X-API-PIN", required = false) String pin) {
        if (!isAuthorized(pin)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        List<AiCacheEntry> entries = (keyword == null || keyword.isBlank())
                ? cacheRepository.findAllByOrderByCreatedAtDesc()
                : cacheRepository.findByPromptPreviewContainingIgnoreCaseOrderByCreatedAtDesc(keyword.trim());

        List<ChatApiResponse> result = entries.stream()
                .map(entry -> toResponse(entry, "LOCAL_CACHE"))
                .toList();
        return ResponseEntity.ok(result);
    }

    private boolean isAuthorized(String pin) {
        if (accessPin.isEmpty()) {
            return true;
        }
        if (pin == null) {
            return false;
        }
        return MessageDigest.isEqual(
                accessPin.getBytes(StandardCharsets.UTF_8),
                pin.trim().getBytes(StandardCharsets.UTF_8));
    }

    @DeleteMapping("/history/{id}")
    public ResponseEntity<Void> deleteHistory(
            @PathVariable Long id,
            @RequestHeader(value = "X-API-PIN", required = false) String pin) {
        if (!isAuthorized(pin)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (cacheRepository.existsById(id)) {
            cacheRepository.deleteById(id);
        }
        return ResponseEntity.noContent().build();
    }

    private String extractReasoning(AssistantMessage output) {
        if (output == null || output.getReasoning() == null || output.getReasoning().isEmpty()) {
            return null;
        }
        String joined = output.getReasoning().stream()
                .map(ReasoningPart::text)
                .filter(Objects::nonNull)
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining("\n\n"));
        return joined.isBlank() ? null : joined;
    }

    private ChatApiResponse toResponse(AiCacheEntry entry, String source) {
        return new ChatApiResponse(
                entry.getId(),
                source,
                entry.getModelId(),
                entry.getOriginalPrompt(),
                entry.getResponse(),
                entry.getReasoning(),
                entry.getPromptTokens(),
                entry.getCompletionTokens(),
                entry.getCreatedAt());
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}