package interview.guide.infrastructure.file;

import interview.guide.common.config.KnowledgeBaseUploadProperties;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/**
 * Limiting the uploading of the knowledge base that is being implemented in an application case, without waiting in queue.
 *
 * <p>Do not replace the frequency limits of requests, nor do you limit the number of requests received or the number of tasks to be quantified from the multipart.
 */
@Component
public class KnowledgeBaseUploadLimiter {

  private final Semaphore permits;

  public KnowledgeBaseUploadLimiter(KnowledgeBaseUploadProperties properties) {
    Assert.isTrue(properties.getMaxConcurrent() > 0, "The upper limit for uploading and sending out the knowledge base must be greater than zero");
    permits = new Semaphore(properties.getMaxConcurrent());
  }

  public <T> T execute(Supplier<T> upload) {
    if (!permits.tryAcquire()) {
      throw new BusinessException(ErrorCode.RATE_LIMIT_EXCEEDED, "The knowledge base is busy. Please try again later.");
    }
    try {
      return upload.get();
    } finally {
      permits.release();
    }
  }
}
