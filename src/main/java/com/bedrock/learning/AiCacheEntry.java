package com.bedrock.learning;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "ai_cache")
public class AiCacheEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "prompt_hash", length = 64, unique = true, nullable = false)
    private String promptHash;

    @Column(name = "prompt_preview", length = 255, nullable = false)
    private String promptPreview;

    @Column(name = "original_prompt", columnDefinition = "LONGTEXT", nullable = false)
    private String originalPrompt;

    @Column(name = "response", columnDefinition = "LONGTEXT", nullable = false)
    private String response;

    @Column(name = "reasoning", columnDefinition = "LONGTEXT")
    private String reasoning;

    @Column(name = "model_id", length = 120, nullable = false)
    private String modelId;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "conversation_id", length = 64)
    private String conversationId;

    public String getConversationId() { return conversationId; }
    public void setConversationId(String conversationId) { this.conversationId = conversationId; }

    protected AiCacheEntry() {}

    public AiCacheEntry(
            String promptHash,
            String promptPreview,
            String originalPrompt,
            String response,
            String reasoning,
            String modelId,
            Integer promptTokens,
            Integer completionTokens) {
        this.promptHash = promptHash;
        this.promptPreview = promptPreview;
        this.originalPrompt = originalPrompt;
        this.response = response;
        this.reasoning = reasoning;
        this.modelId = modelId;
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.createdAt = LocalDateTime.now();
    }

    public void updateResponse(
            String response,
            String reasoning,
            String modelId,
            Integer promptTokens,
            Integer completionTokens) {
        this.response = response;
        this.reasoning = reasoning;
        this.modelId = modelId;
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getPromptHash() { return promptHash; }
    public String getPromptPreview() { return promptPreview; }
    public String getOriginalPrompt() { return originalPrompt; }
    public String getResponse() { return response; }
    public String getReasoning() { return reasoning; }
    public String getModelId() { return modelId; }
    public Integer getPromptTokens() { return promptTokens; }
    public Integer getCompletionTokens() { return completionTokens; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}