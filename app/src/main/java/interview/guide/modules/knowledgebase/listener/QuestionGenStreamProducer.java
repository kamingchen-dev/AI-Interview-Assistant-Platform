package interview.guide.modules.knowledgebase.listener;

import interview.guide.common.async.AbstractStreamProducer;
import interview.guide.common.constant.AsyncTaskStreamConstants;
import interview.guide.infrastructure.redis.RedisService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * The knowledge base topic produces task producers.
 */
@Slf4j
@Component
public class QuestionGenStreamProducer
    extends AbstractStreamProducer<QuestionGenStreamProducer.QuestionGenTaskPayload> {

  public record QuestionGenTaskPayload(Long kbId, String taskId, int retryCount) {
  }

  public QuestionGenStreamProducer(RedisService redisService) {
    super(redisService);
  }

  public boolean sendGenerateTask(Long kbId, String taskId) {
    return sendGenerateTask(kbId, taskId, 0);
  }

  public boolean sendGenerateTask(Long kbId, String taskId, int retryCount) {
    return sendTask(new QuestionGenTaskPayload(kbId, taskId, retryCount));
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
  protected Map<String, String> buildMessage(QuestionGenTaskPayload payload) {
    return Map.of(
        AsyncTaskStreamConstants.FIELD_KB_ID, payload.kbId().toString(),
        AsyncTaskStreamConstants.FIELD_TASK_ID, payload.taskId(),
        AsyncTaskStreamConstants.FIELD_RETRY_COUNT, String.valueOf(payload.retryCount())
    );
  }

  @Override
  protected String payloadIdentifier(QuestionGenTaskPayload payload) {
    return "kbId=" + payload.kbId() + ", taskId=" + payload.taskId();
  }

  @Override
  protected void onSendFailed(QuestionGenTaskPayload payload, String error) {
    log.warn("Could not close temporary folder: %s{}, taskId={}", payload.kbId(), payload.taskId());
  }
}
