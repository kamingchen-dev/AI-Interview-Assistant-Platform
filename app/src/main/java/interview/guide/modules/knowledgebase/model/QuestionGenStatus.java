package interview.guide.modules.knowledgebase.model;

/**
 * Knowledge bank problem generation status
 */
public enum QuestionGenStatus {
    NONE,        // Not started
    QUEUED,      // Waiting for processing
    PROCESSING,  // Generating
    COMPLETED,   // Generate Success
    FAILED       // Generating failed
}
