package interview.guide.modules.knowledgebase.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * RAG chat-related DTO
 */
public class RagChatDTO {

    // == sync, corrected by elderman == ==========

    /**
     * Create Session Request
     */
    public record CreateSessionRequest(
        @NotEmpty(message = "Select at least one knowledge base")
        List<Long> knowledgeBaseIds,

        String title  // Optional, created automatically with empty
    ) {}

    /**
     * Sending Request
     */
    public record SendMessageRequest(
        @NotBlank(message = "The problem is not empty.")
        String question
    ) {}

    /**
     * Update Title Request
     */
    public record UpdateTitleRequest(
        @NotBlank(message = "Title cannot be empty")
        String title
    ) {}

    /**
     * Update knowledge base request
     */
    public record UpdateKnowledgeBasesRequest(
        @NotEmpty(message = "Select at least one knowledge base")
        List<Long> knowledgeBaseIds
    ) {}

    // == sync, corrected by elderman == ==========

    /**
     * Basics of Sessions
     */
    public record SessionDTO(
        Long id,
        String title,
        List<Long> knowledgeBaseIds,
        LocalDateTime createdAt
    ) {}

    /**
     * Session List Item
     */
    public record SessionListItemDTO(
        Long id,
        String title,
        Integer messageCount,
        List<String> knowledgeBaseNames,
        LocalDateTime updatedAt,
        Boolean isPinned
    ) {
      /** Returns the session update time for clients in a different timezone. */
      public String getUpdatedAtInstant() {
        return updatedAt == null ? null : updatedAt.atZone(ZoneId.systemDefault()).toInstant().toString();
      }
    }

    /**
     * Session details (including messages)
     */
    public record SessionDetailDTO(
        Long id,
        String title,
        List<KnowledgeBaseListItemDTO> knowledgeBases,
        List<MessageDTO> messages,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
    ) {}

    /**
     * Message DTO
     */
    public record MessageDTO(
        Long id,
        String type,  // "user" | "assistant"
        String content,
        LocalDateTime createdAt
    ) {}
}
