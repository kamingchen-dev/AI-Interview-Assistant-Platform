package interview.guide.common.async;

import lombok.Data;

import java.time.Duration;

/**
 * The two prefixes share the same structure:
 * {@code app.async.recovery.vectorize} with {@code app.async.recovery.resume-analyze}。
 *
 * <p>Note: The threshold for pending must be greater than the normal waiting time (consumers one-line, multiple large files queued)
 * The processing threshold is the maximum time between two operations heart beats, and the time limit is the maximum time available for the operation to be able to be covered,
 * Includes SDK and business level retry; the 5-minute timeout for LLM is not the deadline for full business call.
 * If cumulatively called above the threshold, Scheduler may resume the task that is still being performed and the attachmentId will only prevent the old results from being stored.
 */
@Data
public abstract class AsyncTaskRecoveryProperties {

    /**
     * Re-activate the dispatch switch; it is closed without affecting the manual retry.
     */
    private boolean enabled = true;

    /**
     * PENDING is considered lost after that time. Default is 10 minutes.
     */
    private Duration pendingThreshold = Duration.ofMinutes(10);

    /**
     * PROCESSING is more than that and has a heartless progress over time, conditioned on the reset of PENDING and the re-drop.
     */
    private Duration processingThreshold = Duration.ofMinutes(15);

    /**
     * Embedding/LLM heart beat interval.
     */
    private Duration heartbeatThrottle = Duration.ofSeconds(30);

    /**
     * Scheduler Interval (ms) for @ScheduledfixedDelay String.
     */
    private long intervalMs = 60_000;

    /**
     * Maximum number of tasks per round scanned separately for each state; maximum number per PENDING and PROCESSING.
     */
    private int batchSize = 10;

    /**
     * The maximum number of times to be recovered automatically, exceeding the reverse FALED, does not recycle the replenishment.
     */
    private int maxRecoveryCount = 3;
}
