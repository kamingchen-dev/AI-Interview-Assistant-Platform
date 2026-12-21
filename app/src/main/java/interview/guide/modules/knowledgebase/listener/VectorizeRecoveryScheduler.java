package interview.guide.modules.knowledgebase.listener;

import interview.guide.common.async.recovery.VectorizeRecoveryProperties;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.model.VectorStatus;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Knowledge base to quantify the task recovery scheduler (P1-07).
 *
 * <p>PENDING super-threshold (disposal) and PROCESSING hyperthrowing (consumer death) are two scenarios.
 * Qualitative atomic propulsion by conditions update before restoration
 * External delivery is done outside the service.
 */
@Slf4j
@Component
public class VectorizeRecoveryScheduler {

  private final KnowledgeBaseRepository knowledgeBaseRepository;
  private final VectorizeStreamProducer producer;
  private final VectorizeRecoveryProperties properties;

  public VectorizeRecoveryScheduler(KnowledgeBaseRepository knowledgeBaseRepository,
                                    VectorizeStreamProducer producer,
                                    VectorizeRecoveryProperties properties) {
    this.knowledgeBaseRepository = knowledgeBaseRepository;
    this.producer = producer;
    this.properties = properties;
  }

  @Scheduled(fixedDelayString = "${app.async.recovery.vectorize.interval-ms:60000}",
      initialDelayString = "${app.async.recovery.vectorize.interval-ms:60000}")
  public void recoverStuckTasks() {
    if (!properties.isEnabled()) {
      return;
    }
    LocalDateTime now = LocalDateTime.now();
    List<KnowledgeBaseEntity> stalePending = knowledgeBaseRepository.findStaleByVectorStatus(
        VectorStatus.PENDING, now.minus(properties.getPendingThreshold()),
        PageRequest.of(0, properties.getBatchSize()));
    for (KnowledgeBaseEntity kb : stalePending) {
      recover(kb.getId(), true);
    }
    List<KnowledgeBaseEntity> staleProcessing = knowledgeBaseRepository.findStaleByVectorStatus(
        VectorStatus.PROCESSING, now.minus(properties.getProcessingThreshold()),
        PageRequest.of(0, properties.getBatchSize()));
    for (KnowledgeBaseEntity kb : staleProcessing) {
      // PROCESSING No progress: Reset PENDING and follow the unified to-do path
      int reset = knowledgeBaseRepository.resetStaleVectorProcessing(
          kb.getId(), LocalDateTime.now().minus(properties.getProcessingThreshold()), LocalDateTime.now());
      if (reset == 1) {
        recover(kb.getId(), false);
      }
    }
  }

  private void recover(Long kbId, boolean alreadyPending) {
    LocalDateTime now = LocalDateTime.now();
    if (alreadyPending) {
      int touched = knowledgeBaseRepository.touchQueuedVectorForRecovery(
          kbId, LocalDateTime.now().minus(properties.getPendingThreshold()), now);
      if (touched != 1) {
        return;   // Modified or restored by another path
      }
    }
    knowledgeBaseRepository.incrementVectorRecoveryCount(kbId);
    KnowledgeBaseEntity kb = knowledgeBaseRepository.findById(kbId).orElse(null);
    if (kb == null) {
      return;
    }
    if (kb.getVectorRecoveryCount() >= properties.getMaxRecoveryCount()) {
      knowledgeBaseRepository.failVectorIfPending(kbId,
          "Automatic recovery up to the maximum (" + kb.getVectorRecoveryCount() + "Please try again manually.", LocalDateTime.now());
      log.warn("Auto-restore to capping for Quantitative Tasks FAILED: kbID={}, recoveryCount={}",
          kbId, kb.getVectorRecoveryCount());
      return;
    }
    boolean sent = producer.sendVectorizeTask(kbId);
    log.info("Refill to Quantified stuck task: kbID={}, sent={}, recoveryCount={}",
        kbId, sent, kb.getVectorRecoveryCount());
  }
}
