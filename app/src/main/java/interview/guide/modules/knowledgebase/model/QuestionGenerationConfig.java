package interview.guide.modules.knowledgebase.model;

/**
 * Knowledge base topic generates a snapshot of parameters.
 */
public record QuestionGenerationConfig(
    String difficulty,
    int questionCount,
    int followUpCount,
    int categoryLimit,
    String llmProvider
) {
}
