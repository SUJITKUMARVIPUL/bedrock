package com.bedrock.learning;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiCacheRepository extends JpaRepository<AiCacheEntry, Long> {
    Optional<AiCacheEntry> findByPromptHash(String promptHash);
    List<AiCacheEntry> findAllByOrderByCreatedAtDesc();
    List<AiCacheEntry> findByPromptPreviewContainingIgnoreCaseOrderByCreatedAtDesc(String keyword);
    List<AiCacheEntry> findByConversationIdOrderByCreatedAtAsc(String conversationId);
}