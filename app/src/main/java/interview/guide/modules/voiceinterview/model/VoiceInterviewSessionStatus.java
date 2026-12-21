package interview.guide.modules.voiceinterview.model;

/**
 * Voice Interview Session Status
 * Voice interview status
 */
public enum VoiceInterviewSessionStatus {
    /**
     * In progress - WebSocket connected, interview ongoing
     */
    IN_PROGRESS,

    /**
     * Paused - User paused or timeout, state saved to DB
     */
    PAUSED,

    /**
     * Completed - Interview finished
     */
    COMPLETED,

    /**
     * Failed - Error occurred
     */
    FAILED
}
