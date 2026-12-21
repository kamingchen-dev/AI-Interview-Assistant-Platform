package interview.guide.modules.knowledgebase.model;

import java.time.LocalDateTime;

/**
 * The problem generates a mission state response.
 */
public record QuestionGenStatusResponse(
    Long knowledgeBaseId,
    QuestionGenStatus questionGenStatus,
    String questionGenTaskId,
    QuestionGenerationConfig questionGenConfig,
    int savedCount,
    int skippedCount,
    String message,
    String error,
    LocalDateTime updatedAt
) {
}
