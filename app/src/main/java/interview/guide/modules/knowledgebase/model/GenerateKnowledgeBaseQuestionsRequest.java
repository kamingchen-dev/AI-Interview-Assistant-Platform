package interview.guide.modules.knowledgebase.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record GenerateKnowledgeBaseQuestionsRequest(
    @Pattern(regexp = "junior|mid|senior", message = "Invalid title")
    String difficulty,
    @Min(value = 1, message = "Minimum number of topics")
    @Max(value = 30, message = "Up to 30 issues")
    int questionCount,
    @Min(value = 0, message = "The number of questions can't be less than zero.")
    @Max(value = 5, message = "Five questions per question.")
    Integer followUpCount,
    @Min(value = 1, message = "At least one in the direction.")
    @Max(value = 5, message = "Five tops.")
    @NotNull(message = "The number of directions cannot be empty.")
    Integer categoryLimit,
    @Size(max = 64, message = "Model provider too long to mark")
    String llmProvider
) {
}
