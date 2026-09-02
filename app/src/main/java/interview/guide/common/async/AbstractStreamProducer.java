package interview.guide.common.async;

import interview.guide.common.constant.AsyncTaskStreamConstants;
import interview.guide.infrastructure.redis.RedisService;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;


@Slf4j
public abstract class AbstractStreamProducer<T> {

    private final RedisService redisService;
    private final RedisStreamProperties streamProperties;

    protected AbstractStreamProducer(RedisService redisService, RedisStreamProperties streamProperties) {
        this.redisService = redisService;
        this.streamProperties = streamProperties;
    }

    protected boolean sendTask(T payload) {
        try {
            String messageId = redisService.streamAdd(
                streamKey(),
                buildMessage(payload),
                streamProperties.getMaxLength()
            );
            log.info("{}任务已发送到Stream: {}, messageId={}",
                taskDisplayName(), payloadIdentifier(payload), messageId);
            return true;
        } catch (Exception e) {
            log.error("发送{}任务失败: {}, error={}",
                taskDisplayName(), payloadIdentifier(payload), e.getMessage(), e);
            onSendFailed(payload, "任务入队失败: " + e.getMessage());
            return false;
        }
    }

    protected String truncateError(String error) {
        if (error == null) {
            return null;
        }
        int limit = streamProperties.getMaxErrorCharacters();
        return error.length() > limit ? error.substring(0, limit) : error;
    }

    protected abstract String taskDisplayName();

    protected abstract String streamKey();

    protected abstract Map<String, String> buildMessage(T payload);

    protected abstract String payloadIdentifier(T payload);

    protected abstract void onSendFailed(T payload, String error);
}
