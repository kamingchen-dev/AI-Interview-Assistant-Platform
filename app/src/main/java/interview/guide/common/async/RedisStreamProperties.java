package interview.guide.common.async;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.redis-stream")
public class RedisStreamProperties {

  private int maxRetries = 3;
  private int batchSize = 10;
  private long pendingIdleTimeoutMs = 300_000;
  private int pendingClaimBatchSize = 10;
  private long pollIntervalMs = 1_000;
  private int maxLength = 1_000;
  private int maxErrorCharacters = 500;
}
