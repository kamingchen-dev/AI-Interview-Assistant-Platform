package interview.guide.modules.knowledgebase.model;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

public record CreateKnowledgeBaseQuestionRequest(
    String difficulty,
    String type,
    @NotBlank(message = "The interview is not empty.")
    String category,
    @NotBlank(message = "The subject cannot be empty.")
    String question,
    String topicSummary,
    String referenceAnswer,
    List<String> keyPoints,
    String scoringRubric,
    List<KnowledgeBaseQuestionFollowUpDTO> followUps,
    String sourceContext,
    KnowledgeBaseQuestionStatus status
) {
}
