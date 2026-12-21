package interview.guide.modules.knowledgebase.model;

import jakarta.validation.constraints.NotNull;

public record UpdateKnowledgeBaseQuestionStatusRequest(
    @NotNull(message = "The title state cannot be empty")
    KnowledgeBaseQuestionStatus status
) {
}
