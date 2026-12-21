package interview.guide.modules.knowledgebase.listener;

import interview.guide.common.async.AbstractStreamConsumer;
import interview.guide.common.constant.AsyncTaskStreamConstants;
import interview.guide.infrastructure.redis.RedisService;
import interview.guide.modules.knowledgebase.model.QuestionGenerationConfig;
import interview.guide.modules.knowledgebase.service.KnowledgeBaseQuestionGenerationService;
import interview.guide.modules.knowledgebase.service.QuestionGenerationStateService;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.stream.StreamMessageId;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Knowledge bank topic generation Streat Consumer.
 */
@Slf4j
@Component
public class QuestionGenStreamConsumer
    extends AbstractStreamConsumer<QuestionGenStreamConsumer.QuestionGenPayload> {

  private final KnowledgeBaseQuestionGenerationService generationService;
  private final QuestionGenerationStateService stateService;
  private final QuestionGenStreamProducer producer;

  public record QuestionGenPayload(Long kbId, String taskId, int retryCount, String attemptId) {
    public QuestionGenPayload(Long kbId, String taskId, int retryCount) {
      this(kbId, taskId, retryCount, UUID.randomUUID().toString());
    }
  }

  public QuestionGenStreamConsumer(
      RedisService redisService,
      KnowledgeBaseQuestionGenerationService generationService,
      QuestionGenerationStateService stateService,
      QuestionGenStreamProducer producer
  ) {
    super(redisService);
    this.generationService = generationService;
    this.stateService = stateService;
    this.producer = producer;
  }

  @Override
  protected String taskDisplayName() {
    return "Title Generation";
  }

  @Override
  protected String streamKey() {
    return AsyncTaskStreamConstants.KB_QUESTION_GEN_STREAM_KEY;
  }

  @Override
  protected String groupName() {
    return AsyncTaskStreamConstants.KB_QUESTION_GEN_GROUP_NAME;
  }

  @Override
  protected String consumerPrefix() {
    return AsyncTaskStreamConstants.KB_QUESTION_GEN_CONSUMER_PREFIX;
  }

  @Override
  protected String threadName() {
    return "question-gen-consumer";
  }

  @Override
  protected QuestionGenPayload parsePayload(
      StreamMessageId messageId,
      Map<String, String> data
  ) {
    String kbId = data.get(AsyncTaskStreamConstants.FIELD_KB_ID);
    String taskId = data.get(AsyncTaskStreamConstants.FIELD_TASK_ID);
    if (kbId == null || taskId == null) {
      log.warn("Can not get message: %s %s{}", messageId);
      return null;
    }
    return new QuestionGenPayload(Long.parseLong(kbId), taskId, parseRetryCount(data));
  }

  @Override
  protected String payloadIdentifier(QuestionGenPayload payload) {
    return "kbId=" + payload.kbId() + ", taskId=" + payload.taskId();
  }

  @Override
  protected void markProcessing(QuestionGenPayload payload) {
    // The title is generated using the TryMarkProcessing atom.
  }

  @Override
  protected boolean tryMarkProcessing(QuestionGenPayload payload) {
    return stateService.tryMarkProcessing(
        payload.kbId(), payload.taskId(), payload.attemptId(), payload.retryCount());
  }

  @Override
  protected void processBusiness(QuestionGenPayload payload) {
    QuestionGenerationConfig config = stateService.getConfig(payload.kbId(), payload.taskId());
    generationService.executeGeneration(payload.kbId(), payload.taskId(), payload.attemptId(), config);
  }

  @Override
  protected void markCompleted(QuestionGenPayload payload) {
    // Title replacement and COMPLETED status have been submitted in the same matter.
  }

  @Override
  protected void markFailed(QuestionGenPayload payload, String error) {
    stateService.markFailed(payload.kbId(), payload.taskId(), payload.attemptId());
  }

  @Override
  protected void retryMessage(QuestionGenPayload payload, int retryCount) {
    if (!stateService.resetForRetry(payload.kbId(), payload.taskId(), payload.attemptId())) {
      log.info("The title creation task is disabled and no retrying: kbID={}, taskId={}",
          payload.kbId(), payload.taskId());
      return;
    }
    producer.sendGenerateTask(payload.kbId(), payload.taskId(), retryCount);
  }
}
