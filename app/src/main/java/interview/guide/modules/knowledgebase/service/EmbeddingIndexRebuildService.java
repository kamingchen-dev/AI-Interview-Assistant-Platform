package interview.guide.modules.knowledgebase.service;

import interview.guide.common.ai.LlmProviderRegistry;
import interview.guide.common.log.ErrorLogSanitizer;
import interview.guide.common.transaction.TransactionalExecutor;
import interview.guide.modules.knowledgebase.repository.EmbeddingIndexRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@Profile("!rag-eval")
@Slf4j
@RequiredArgsConstructor
public class EmbeddingIndexRebuildService {
  private final EmbeddingIndexRepository indexes;
  private final LlmProviderRegistry registry;
  private final TransactionalExecutor transactions;

  @Scheduled(fixedRateString = "${app.ai.embedding-rebuild-interval-ms:2000}")
  public void rebuildBatch() {
    var job = indexes.claim(UUID.randomUUID());
    if (job == null) return;
    try {
      var chunks = indexes.missing(job);
      if (chunks.isEmpty()) {
        transactions.run(() -> {
          if (!indexes.lockLease(job)) return;
          if (indexes.missing(job).isEmpty()) indexes.publish(job);
          else indexes.release(job, false);
        });
        return;
      }
      var model = registry.getEmbeddingModel(job.provider());
      var embeddings = model.embed(chunks.stream().map(EmbeddingIndexRepository.Chunk::content).toList());
      if (embeddings.size() != chunks.size()
          || !embeddings.stream().allMatch(EmbeddingIndexRebuildService::validCosineVector)) {
        throw new IllegalStateException("Ebedding batch must return 1024 dimensions limited non-zero vectors per block");
      }
      transactions.run(() -> {
        if (!indexes.lockLease(job)) return;
        indexes.saveBatch(job, chunks, embeddings);
        indexes.release(job, false);
      });
    } catch (Exception ex) {
      indexes.release(job, true);
      log.warn("Re-establishment of vector index failed, current model continues to provide service: provider={}", job.provider(), ErrorLogSanitizer.forLogging(ex));
    }
  }

  private static boolean validCosineVector(float[] vector) {
    if (vector == null || vector.length != 1024) return false;
    boolean nonzero = false;
    for (float value : vector) {
      if (!Float.isFinite(value)) return false;
      nonzero |= value != 0;
    }
    return nonzero;
  }
}
