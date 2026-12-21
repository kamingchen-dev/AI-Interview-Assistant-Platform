package interview.guide.modules.knowledgebase.model;

import java.time.LocalDateTime;

/**
 * KnowledgeBase List Item DTO
 * Convert using MapStruct, see KnowldgeBaseMapper
 */
public record KnowledgeBaseListItemDTO(
    Long id,
    String name,
    String category,
    String originalFilename,
    Long fileSize,
    String contentType,
    LocalDateTime uploadedAt,
    LocalDateTime lastAccessedAt,
    Integer accessCount,
    Integer questionCount,
    VectorStatus vectorStatus,
    String vectorError,
    Integer chunkCount,
    QuestionGenStatus questionGenStatus,
    String questionGenError
) {
}

