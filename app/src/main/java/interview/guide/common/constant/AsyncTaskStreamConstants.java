package interview.guide.common.constant;

/**
 * Apologize task Redis Stream Generic Constant
 * Include a knowledge base to quantify and profile the configuration of two agile tasks
 */
public final class AsyncTaskStreamConstants {

    private AsyncTaskStreamConstants() {
        // Private Constructive Function to Prevent Evictions
    }

    // == sync, corrected by elderman == ==========

    /**
     * Try the number segment again
     */
    public static final String FIELD_RETRY_COUNT = "retryCount";

    // == sync, corrected by elderman == ==========

    /**
     * Maximum number of retryes
     */
    public static final int MAX_RETRY_COUNT = 3;

    /**
     * Batch size per pull
     */
    public static final int BATCH_SIZE = 10;

    /**
     * Ending message is allowed to be recognized by the current consumer after it has been idle for more than that time (ms)
     */
    public static final long PENDING_IDLE_TIMEOUT_MS = 5 * 60 * 1000;

    /**
     * Maximum number of message message recovered per round
     */
    public static final int PENDING_CLAIM_BATCH_SIZE = 10;

    /**
     * Consumer rounding interval (ms)
     */
    public static final long POLL_INTERVAL_MS = 1000;

    /**
     * Streat Maximum Length (auto-cut old messages to prevent infinity)
     */
    public static final int STREAM_MAX_LEN = 1000;

    // = = = = = knowledge base to quantify Stream configuration ==========

    /**
     * Knowledge Base Quantification
     */
    public static final String KB_VECTORIZE_STREAM_KEY = "knowledgebase:vectorize:stream";

    /**
     * The knowledge base quantifys Consumer Group names
     */
    public static final String KB_VECTORIZE_GROUP_NAME = "vectorize-group";

    /**
     * Quantified Consumer Name Prefix for Knowledge Base
     */
    public static final String KB_VECTORIZE_CONSUMER_PREFIX = "vectorize-consumer-";

    /**
     * Knowledge bank ID fields
     */
    public static final String FIELD_KB_ID = "kbId";

    // == sync, corrected by elderman == ==========

    /**
     * Diagram Analysis
     */
    public static final String RESUME_ANALYZE_STREAM_KEY = "resume:analyze:stream";

    /**
     * Consumer Group Name
     */
    public static final String RESUME_ANALYZE_GROUP_NAME = "analyze-group";

    /**
     * Resumation analysis Consumer prefix
     */
    public static final String RESUME_ANALYZE_CONSUMER_PREFIX = "analyze-consumer-";

    /**
     * D.V.D. field
     */
    public static final String FIELD_RESUME_ID = "resumeId";

    // == sync, corrected by elderman == ==========

    /**
     * Interview evaluation
     */
    public static final String INTERVIEW_EVALUATE_STREAM_KEY = "interview:evaluate:stream";

    /**
     * Interview evaluation Consumer Group Name
     */
    public static final String INTERVIEW_EVALUATE_GROUP_NAME = "evaluate-group";

    /**
     * Interview evaluation Consumer prefix
     */
    public static final String INTERVIEW_EVALUATE_CONSUMER_PREFIX = "evaluate-consumer-";

    /**
     * Interview Session ID Field
     */
    public static final String FIELD_SESSION_ID = "sessionId";

    // == sync, corrected by elderman == ==========

    /**
     * Speech interview evaluation
     */
    public static final String VOICE_EVALUATE_STREAM_KEY = "voice:evaluate:stream";

    /**
     * Speech Interview Evaluation Consumer Group Name
     */
    public static final String VOICE_EVALUATE_GROUP_NAME = "voice-evaluate-group";

    /**
     * Voice interview evaluation Consumer prefix
     */
    public static final String VOICE_EVALUATE_CONSUMER_PREFIX = "voice-evaluate-consumer-";

    /**
     * Voice interview ID field
     */
    public static final String FIELD_VOICE_SESSION_ID = "voiceSessionId";

    // = = knowledge base problem generation Streat configuration ==========

    /**
     * KnowledgeBase Problem Generation
     */
    public static final String KB_QUESTION_GEN_STREAM_KEY = "knowledgebase:question-gen:stream";

    /**
     * Consumer Group Name for Knowledge Base Problem Generation
     */
    public static final String KB_QUESTION_GEN_GROUP_NAME = "question-gen-group";

    /**
     * KnowledgeBase Generation Consumer Name Prefix
     */
    public static final String KB_QUESTION_GEN_CONSUMER_PREFIX = "question-gen-consumer-";

    /**
     * Task ID field (for stylistic judgement)
     */
    public static final String FIELD_TASK_ID = "taskId";

    /**
     * Difficulty Fields
     */
    public static final String FIELD_DIFFICULTY = "difficulty";

    /**
     * Title Quantity Fields
     */
    public static final String FIELD_QUESTION_COUNT = "questionCount";

    /**
     * Quantity field to query
     */
    public static final String FIELD_FOLLOW_UP_COUNT = "followUpCount";

    /**
     * Direction Quantity Fields
     */
    public static final String FIELD_CATEGORY_LIMIT = "categoryLimit";

    /**
     * LLM Provider field
     */
    public static final String FIELD_LLM_PROVIDER = "llmProvider";
}
