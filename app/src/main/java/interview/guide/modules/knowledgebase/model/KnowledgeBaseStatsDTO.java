package interview.guide.modules.knowledgebase.model;


public record KnowledgeBaseStatsDTO(
    long totalCount,
    long totalQuestionCount,
    long totalAccessCount,
    long completedCount,
    long processingCount
) {
}
