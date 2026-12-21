package interview.guide.modules.resume.listener;

import interview.guide.common.async.AbstractStreamConsumer;
import interview.guide.common.constant.AsyncTaskStreamConstants;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.log.ErrorLogSanitizer;
import interview.guide.common.model.AsyncTaskStatus;
import interview.guide.infrastructure.redis.RedisService;
import interview.guide.modules.interview.model.ResumeAnalysisResponse;
import interview.guide.modules.resume.model.ResumeEntity;
import interview.guide.modules.resume.repository.ResumeRepository;
import interview.guide.modules.resume.service.ResumeGradingService;
import interview.guide.modules.resume.service.ResumeParseService;
import interview.guide.modules.resume.service.ResumePersistenceService;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.stream.StreamMessageId;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Diagram analysis Stream Consumer
 * Responsible for the execution of the AI analysis from Redis Stream consumption messages
 */
@Slf4j
@Component
public class AnalyzeStreamConsumer extends AbstractStreamConsumer<AnalyzeStreamConsumer.AnalyzePayload> {

    private final ResumeGradingService gradingService;
    private final ResumePersistenceService persistenceService;
    private final ResumeRepository resumeRepository;
    private final ResumeParseService parseService;

    public AnalyzeStreamConsumer(
        RedisService redisService,
        ResumeGradingService gradingService,
        ResumePersistenceService persistenceService,
        ResumeRepository resumeRepository,
        ResumeParseService parseService
    ) {
        super(redisService);
        this.gradingService = gradingService;
        this.persistenceService = persistenceService;
        this.resumeRepository = resumeRepository;
        this.parseService = parseService;
    }

    static final class AnalyzePayload {

        private final Long resumeId;
        private String attemptId;

        AnalyzePayload(Long resumeId) {
            this.resumeId = resumeId;
        }

        Long resumeId() {
            return resumeId;
        }

        String attemptId() {
            return attemptId;
        }

        void setAttemptId(String attemptId) {
            this.attemptId = attemptId;
        }
    }

    @Override
    protected String taskDisplayName() {
        return "Resume Analysis";
    }

    @Override
    protected String streamKey() {
        return AsyncTaskStreamConstants.RESUME_ANALYZE_STREAM_KEY;
    }

    @Override
    protected String groupName() {
        return AsyncTaskStreamConstants.RESUME_ANALYZE_GROUP_NAME;
    }

    @Override
    protected String consumerPrefix() {
        return AsyncTaskStreamConstants.RESUME_ANALYZE_CONSUMER_PREFIX;
    }

    @Override
    protected String threadName() {
        return "analyze-consumer";
    }

    @Override
    protected AnalyzePayload parsePayload(StreamMessageId messageId, Map<String, String> data) {
        String resumeIdStr = data.get(AsyncTaskStreamConstants.FIELD_RESUME_ID);
        if (resumeIdStr == null) {
            log.warn("Message formatted wrong, skipping: messageId={}", messageId);
            return null;
        }
        // Compatible with old format messages: the content field is simply ignored and the text is based on the database entity
        return new AnalyzePayload(Long.parseLong(resumeIdStr));
    }

    @Override
    protected String payloadIdentifier(AnalyzePayload payload) {
        return "resumeId=" + payload.resumeId();
    }

    @Override
    protected boolean shouldSkip(AnalyzePayload payload) {
        return resumeRepository.findById(payload.resumeId())
            .map(resume -> resume.getAnalyzeStatus() == AsyncTaskStatus.COMPLETED)
            .orElse(true);
    }

    /**
     * The condition is no longer used under the condition-based mode.
     */
    @Override
    protected void markProcessing(AnalyzePayload payload) {
        // Try Mark Processing
    }

    /**
     * Access: Only successful consumers of PENDING — PROCESSING are on mission (multiple examples of avoidance of repetition).
     */
    @Override
    protected boolean tryMarkProcessing(AnalyzePayload payload) {
        String attemptId = UUID.randomUUID().toString();
        boolean claimed = resumeRepository.tryMarkAnalyzeProcessing(
            payload.resumeId(), attemptId, java.time.LocalDateTime.now()) == 1;
        if (claimed) {
            payload.setAttemptId(attemptId);
        }
        return claimed;
    }

    @Override
    protected void processBusiness(AnalyzePayload payload) {
        Long resumeId = payload.resumeId();
        ResumeEntity resume = resumeRepository.findById(resumeId).orElse(null);
        if (resume == null) {
            log.warn("The curriculum vitae has been deleted and the analysis task has been skipped: resumeId={}", resumeId);
            return;
        }

        String resumeText = resume.getResumeText();
        if (isBlank(resumeText)) {
            // History text is empty, text is restored from RustFS and refilled with stand-alone short-actions
            resumeText = parseService.downloadAndParseContent(
                resume.getStorageKey(), resume.getOriginalFilename());
            // Download + Parsing to complete heartbeat
            heartbeat(payload);
            if (isBlank(resumeText)) {
                throw new BusinessException(ErrorCode.RESUME_PARSE_FAILED, "Could not extract text from the resume");
            }
            persistenceService.updateResumeText(resumeId, resumeText);
        }

        ResumeAnalysisResponse analysis = gradingService.analyzeResume(resumeText);
        // LLM analysis completes the heartbeat (single external call without loop; analysis timeout must be less than PROCESSING threshold)
        heartbeat(payload);
        ResumeEntity latestResume = resumeRepository.findById(resumeId).orElse(null);
        if (latestResume == null) {
            log.warn("Curricula vitae were deleted during analysis, skipping save results: resumeId={}", resumeId);
            return;
        }
        persistenceService.saveAnalysisIfOwned(resumeId, payload.attemptId(), analysis);
    }

    private void heartbeat(AnalyzePayload payload) {
        int updated = resumeRepository.heartbeatAnalyzeProcessing(
            payload.resumeId(), payload.attemptId(), java.time.LocalDateTime.now());
        if (updated != 1) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "The power to analyse mission performance has lapsed");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    @Override
    protected void markCompleted(AnalyzePayload payload) {
        // Condition: Status is no longer proc-op when the PROCESSING is not covered
        resumeRepository.completeAnalyzeIfProcessing(
            payload.resumeId(), payload.attemptId(), java.time.LocalDateTime.now());
    }

    @Override
    protected void markFailed(AnalyzePayload payload, String error) {
        resumeRepository.failAnalyzeIfProcessing(
            payload.resumeId(), payload.attemptId(), truncateError(error),
            java.time.LocalDateTime.now());
    }

    @Override
    protected void retryMessage(AnalyzePayload payload, int retryCount) {
        Long resumeId = payload.resumeId();
        // Accompanied replacement for condition: PROCESSING — PENDING was successfully redelivered, otherwise only recorded and ACK dropped
        int reset = resumeRepository.resetAnalyzeToPending(
            resumeId, payload.attemptId(), java.time.LocalDateTime.now());
        if (reset != 1) {
            log.warn("Retrying replacement failed (task completed or status no longer matched), ACK discard: resumeId={}, retryCount={}", resumeId, retryCount);
            return;
        }
        try {
            Map<String, String> message = Map.of(
                AsyncTaskStreamConstants.FIELD_RESUME_ID, resumeId.toString(),
                AsyncTaskStreamConstants.FIELD_RETRY_COUNT, String.valueOf(retryCount)
            );

            redisService().streamAdd(
                AsyncTaskStreamConstants.RESUME_ANALYZE_STREAM_KEY,
                message,
                AsyncTaskStreamConstants.STREAM_MAX_LEN
            );
            log.info("The CV analysis mission has been re-established:{}, retryCount={}", resumeId, retryCount);

        } catch (Exception e) {
            log.error("Retrying failed: resumeId={}, error={}", resumeId,
                ErrorLogSanitizer.summarize(e), ErrorLogSanitizer.forLogging(e));
            // Reloading FALED to avoid stopping at PENDING to restore the scheduler to repeat the drop
            resumeRepository.failAnalyzeIfPending(
                resumeId, "Retrying failed.", java.time.LocalDateTime.now());
        }
    }


}
