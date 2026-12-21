package interview.guide.modules.knowledgebase.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CreateKnowledgeBaseInterviewRequest(
    @NotNull(message = "The knowledge base can't be empty.")
    Long knowledgeBaseId,
    // The interview direction is empty. It is an empty expression of the enabled topics that cover all the directions of the knowledge base.
    String category,
    String difficulty,
    @Min(value = 1, message = "Minimum number of major questions")
    @Max(value = 20, message = "Number of major questions up to 20")
    int mainQuestionCount,
    @Min(value = 0, message = "The number of questions can't be less than zero.")
    @Max(value = 5, message = "Five questions per question.")
    int followUpCount,
    String llmProvider
) {
}
