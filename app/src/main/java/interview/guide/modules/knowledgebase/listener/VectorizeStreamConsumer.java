package interview.guide.modules.knowledgebase.listener;

import interview.guide.common.async.AbstractStreamConsumer;
import interview.guide.common.constant.AsyncTaskStreamConstants;
import interview.guide.common.log.ErrorLogSanitizer;
import interview.guide.infrastructure.redis.RedisService;
import interview.guide.modules.knowledgebase.model.VectorStatus;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.log.ErrorLogSanitizer;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseRepository;
import interview.guide.common.async.recovery.VectorizeRecoveryProperties;
import interview.guide.modules.knowledgebase.service.KnowledgeBaseParseService;
import interview.guide.modules.knowledgebase.service.KnowledgeBaseVectorService;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.stream.StreamMessageId;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Knowledge base to quantify Stream Consumers
 * Responsible for the quantification of consumption from Redis Stream
 */
@Slf4j
@Component
public class VectorizeStreamConsumer extends AbstractStreamConsumer<VectorizeStreamConsumer.VectorizePayload> {

    private final KnowledgeBaseVectorService vectorService;
    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final KnowledgeBaseParseService parseService;
    private final VectorizeRecoveryProperties recoveryProperties;
    /** Current task Embedding Heart beat last time in the library (zero when received), only memory state */
    private volatile long lastEmbeddingHeartbeatNanos;

    public VectorizeStreamConsumer(
        RedisService redisService,
        KnowledgeBaseVectorService vectorService,
        KnowledgeBaseRepository knowledgeBaseRepository,
        KnowledgeBaseParseService parseService,
        VectorizeRecoveryProperties recoveryProperties
    ) {
        super(redisService);
        this.vectorService = vectorService;
        this.knowledgeBaseRepository = knowledgeBaseRepository;
        this.parseService = parseService;
        this.recoveryProperties = recoveryProperties;
    }

    static final class VectorizePayload {

        private final Long kbId;
        private String attemptId;

        VectorizePayload(Long kbId) {
            this.kbId = kbId;
        }

        Long kbId() {
            return kbId;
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
        return "Indexing";
    }

    @Override
    protected String streamKey() {
        return AsyncTaskStreamConstants.KB_VECTORIZE_STREAM_KEY;
    }

    @Override
    protected String groupName() {
        return AsyncTaskStreamConstants.KB_VECTORIZE_GROUP_NAME;
    }

    @Override
    protected String consumerPrefix() {
        return AsyncTaskStreamConstants.KB_VECTORIZE_CONSUMER_PREFIX;
    }

    @Override
    protected String threadName() {
        return "vectorize-consumer";
    }

    @Override
    protected VectorizePayload parsePayload(StreamMessageId messageId, Map<String, String> data) {
        String kbIdStr = data.get(AsyncTaskStreamConstants.FIELD_KB_ID);
        if (kbIdStr == null) {
            log.warn("Message formatted wrong, skipping: messageId={}", messageId);
            return null;
        }
        // Compatible with old format messages: the content field is ignored directly and the text is based on the database entity + RustFS
        return new VectorizePayload(Long.parseLong(kbIdStr));
    }

    @Override
    protected String payloadIdentifier(VectorizePayload payload) {
        return "kbId=" + payload.kbId();
    }

    @Override
    protected boolean shouldSkip(VectorizePayload payload) {
        return knowledgeBaseRepository.findById(payload.kbId())
            .map(kb -> kb.getVectorStatus() == VectorStatus.COMPLETED)
            .orElse(true);
    }

    /**
     * The condition-based mode is no longer used (the practice of copying the subject to generate consumers).
     */
    @Override
    protected void markProcessing(VectorizePayload payload) {
        // Try Mark Processing
    }

    /**
     * Access: Only successful consumers of PENDING — PROCESSING are on mission (multiple examples of avoidance of repetition).
     */
    @Override
    protected boolean tryMarkProcessing(VectorizePayload payload) {
        String attemptId = UUID.randomUUID().toString();
        boolean claimed = knowledgeBaseRepository.tryMarkVectorProcessing(
            payload.kbId(), attemptId, java.time.LocalDateTime.now()) == 1;
        if (claimed) {
            payload.setAttemptId(attemptId);
            lastEmbeddingHeartbeatNanos = 0;
        }
        return claimed;
    }

    /**
     * Heart beat: The condition of the short-services independent is updated, only to advance lines that remain PROCESSING.
     */
    private void heartbeat(VectorizePayload payload) {
        int updated = knowledgeBaseRepository.heartbeatVectorProcessing(
            payload.kbId(), payload.attemptId(), java.time.LocalDateTime.now());
        if (updated != 1) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "The authority to quantify tasks has expired");
        }
    }

    /**
     * Ebedding Phase Heart beat: The last time you exceeded the threshold is only one time you write the library.
     */
    void throttledEmbeddingHeartbeat(VectorizePayload payload) {
        long now = System.nanoTime();
        long throttleNanos = recoveryProperties.getHeartbeatThrottle().toNanos();
        if (lastEmbeddingHeartbeatNanos != 0 && now - lastEmbeddingHeartbeatNanos < throttleNanos) {
            return;
        }
        heartbeat(payload);
        lastEmbeddingHeartbeatNanos = now;
    }

    @Override
    protected void processBusiness(VectorizePayload payload) {
        Long kbId = payload.kbId();
        KnowledgeBaseEntity kb = knowledgeBaseRepository.findById(kbId).orElse(null);
        if (kb == null) {
            log.warn("The knowledge base has been deleted and the task is skipping to be quantified: kbID={}", kbId);
            return;
        }
        if (isBlank(kb.getStorageKey()) || isBlank(kb.getOriginalFilename())) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "The knowledge base lacks stored information to download the original file");
        }
        String content = parseService.downloadAndParseContent(kb.getStorageKey(), kb.getOriginalFilename());
        // Download + Parsing to complete heartbeat
        heartbeat(payload);
        if (content == null || content.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Could not extract text from the file");
        }
        vectorService.vectorizeAndStore(kbId, content, payload.attemptId(), () -> {
            // Split with the beats of each Embedding batch
            throttledEmbeddingHeartbeat(payload);
        }, new KnowledgeBaseVectorService.SourceInfo(kb.getName(), kb.getOriginalFilename(), kb.getFileHash()));
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    @Override
    protected void markCompleted(VectorizePayload payload) {
        // Conditional writing: state is no longer the same as PROCESSING (reverted/retacted), no-op to prevent covering other people's results
        knowledgeBaseRepository.completeVectorIfProcessing(
            payload.kbId(), payload.attemptId(), java.time.LocalDateTime.now());
    }

    @Override
    protected void markFailed(VectorizePayload payload, String error) {
        knowledgeBaseRepository.failVectorIfProcessing(
            payload.kbId(), payload.attemptId(), truncateError(error),
            java.time.LocalDateTime.now());
    }

    @Override
    protected void retryMessage(VectorizePayload payload, int retryCount) {
        Long kbId = payload.kbId();
        // Complement to condition: PROCESSING  PENDING successfully re-distributed, otherwise the task is completed/ replaced, only recorded and ACK discarded
        int reset = knowledgeBaseRepository.resetVectorToPending(
            kbId, payload.attemptId(), java.time.LocalDateTime.now());
        if (reset != 1) {
            log.warn("Retrying replacement failed (task completed or status no longer matches), ACK discard: kbID={}, retryCount={}", kbId, retryCount);
            return;
        }
        try {
            Map<String, String> message = Map.of(
                AsyncTaskStreamConstants.FIELD_KB_ID, kbId.toString(),
                AsyncTaskStreamConstants.FIELD_RETRY_COUNT, String.valueOf(retryCount)
            );

            redisService().streamAdd(
                AsyncTaskStreamConstants.KB_VECTORIZE_STREAM_KEY,
                message,
                AsyncTaskStreamConstants.STREAM_MAX_LEN
            );
            log.info("Re-entering of quantified tasks: kbID={}, retryCount={}", kbId, retryCount);

        } catch (Exception e) {
            log.error("Failed to retry into the queue: kbID={}, error={}", kbId,
                ErrorLogSanitizer.summarize(e), ErrorLogSanitizer.forLogging(e));
            knowledgeBaseRepository.failVectorIfPending(
                kbId, "Retrying failed.", java.time.LocalDateTime.now());
        }
    }


}
