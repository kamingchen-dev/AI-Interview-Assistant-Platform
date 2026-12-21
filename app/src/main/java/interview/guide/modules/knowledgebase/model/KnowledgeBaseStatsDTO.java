package interview.guide.modules.knowledgebase.model;

/**
 * Knowledgebank statistical information DTO
 */
public record KnowledgeBaseStatsDTO(
    long totalCount,           // Total knowledge base
    long totalQuestionCount,   // Total number of questions
    long totalAccessCount,     // Total number of visits
    long completedCount,       // Quantified quantities completed
    long processingCount       // Number of processed
) {
}
