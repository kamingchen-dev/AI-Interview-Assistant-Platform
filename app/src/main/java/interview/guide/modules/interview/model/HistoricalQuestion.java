package interview.guide.modules.interview.model;

/**
 * Summary of the topics of the historical interview (for presentation)
 *
 * @param question      Original Question
 * @param type          Skyl category key, like "MYSQL," "JAVA"
 * @param topicSummary  Knowledge point summary, such as "Redis RDB/AOF Persistence Contrast"; the first few words of the question are intercepted by the caller when the net is
 */
public record HistoricalQuestion(String question, String type, String topicSummary) {}
