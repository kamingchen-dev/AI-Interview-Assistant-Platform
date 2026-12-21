package interview.guide.modules.voiceinterview.context;

import interview.guide.modules.voiceinterview.config.VoiceInterviewProperties;
import interview.guide.modules.voiceinterview.model.VoiceInterviewMessageEntity;
import interview.guide.modules.voiceinterview.repository.VoiceInterviewMessageRepository;
import interview.guide.modules.voiceinterview.service.VoiceInterviewService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The context of the speech interview is marked with a boundary loader (P1-06).
 *
 * <p>Move "Dataload + Compressed Arrange" from WebSocket Handler and ensure that there are boundaries to the database side reading:
 * Reads " Recent Window + One Summary Lot " at most, and does not read all of the long session history.
 *
 * <p>with {@link VoiceContextCompressor} : The turns that are passed in are "pending paragraph + nearest window",
 * CoveredTurns persistent 0 (pending already after the border is covered); new border coverage after compressed success
 * = turns.get (compressed.covered Turns()-1.SequenceNum, lock check is not returned.
 *
 * <p>Old SUMMARY line (new boundary field empty): Only OFFSET/LIMIT 1 is used to locate the original N message to move the border,
 * Do not read and resum full. Context Compression.enabled=false retains the full branch (locally only).
 */
@Slf4j
@Component
public class VoiceHistoryLoader {

  private final VoiceInterviewMessageRepository messageRepository;
  private final VoiceInterviewService interviewService;
  private final VoiceContextCompressor compressor;
  private final VoiceInterviewProperties properties;

  public VoiceHistoryLoader(VoiceInterviewMessageRepository messageRepository,
                            VoiceInterviewService interviewService,
                            VoiceContextCompressor compressor,
                            VoiceInterviewProperties properties) {
    this.messageRepository = messageRepository;
    this.interviewService = interviewService;
    this.compressor = compressor;
    this.properties = properties;
  }

  /**
   * Load and compress the session history and return the formatted text line (including optional summary lines).
   */
  public List<String> loadHistory(String sessionId, String llmProvider) {
    var cfg = properties.getContextCompression();
    if (!cfg.isEnabled()) {
      // The only full branch: enabled=false only for local screening purposes and production defaults are not allowed to enter
      log.warn("Context compression closed and voice history read full (locally only): sessionId={}", sessionId);
      return loadUncompressed(sessionId);
    }
    try {
      return loadBounded(sessionId, llmProvider, cfg);
    } catch (Exception e) {
      log.warn("Voice history has a boundary load failed, downgraded to nearest window: sessionId={}, error={}",
          sessionId, e.getClass().getSimpleName(), e);
      return loadWindowOnly(sessionId);
    }
  }

  private List<String> loadBounded(String sessionId, String llmProvider,
                                   VoiceInterviewProperties.ContextCompressionConfig cfg) {
    Long sessionIdLong = Long.parseLong(sessionId);
    int windowSize = cfg.getWindowSize();
    int batchSize = cfg.getSummaryBatchSize();

    // 1. Read SUMMARY line (one-line query)
    VoiceInterviewMessageEntity summaryRow = interviewService.loadSummaryRow(sessionId).orElse(null);
    String cachedSummary = summaryRow != null
        ? VoiceInterviewMessageEntity.trimToNull(summaryRow.getAiGeneratedText()) : null;
    Integer coveredSequenceNum = summaryRow != null
        ? summaryRow.getSummaryCoveredSequenceNum() : null;
    if (summaryRow != null && coveredSequenceNum == null) {
      // 2. Old data migration: Only OFFSET/LIMIT 1 is used to locate section N, not read full and not resumed
      coveredSequenceNum = migrateLegacyBoundary(sessionIdLong,
          summaryRow.getSequenceNum());
      interviewService.saveSummaryRow(sessionId, cachedSummary, coveredSequenceNum);
    }

    // 3. Reverse Recent Window and Re-increment Memory
    List<VoiceInterviewMessageEntity> recentDesc = messageRepository
        .findBySessionIdAndMessageTypeNotOrderBySequenceNumDesc(
            sessionIdLong, VoiceInterviewMessageEntity.MESSAGE_TYPE_SUMMARY,
            PageRequest.of(0, windowSize));
    List<VoiceInterviewMessageEntity> recent = new ArrayList<>(recentDesc);
    java.util.Collections.reverse(recent);

    // 4. To be summarized after the boundary and before the nearest window (upgrade, up to one batch).
    //    No SUMMARY line was picked 0; only one batch per round was advanced and a large historical backlog could not be filled by one load.
    Integer windowMin = recent.isEmpty() ? null : recent.getFirst().getSequenceNum();
    List<VoiceInterviewMessageEntity> pending = List.of();
    int after = coveredSequenceNum != null ? coveredSequenceNum : 0;
    // Unsummated messages outside windows are necessarily missing when the window is not filled, skipping sending queries
    if (windowMin != null && recent.size() >= windowSize && windowMin > after) {
      pending = messageRepository
          .findBySessionIdAndMessageTypeNotAndSequenceNumGreaterThanAndSequenceNumLessThanOrderBySequenceNumAsc(
              sessionIdLong, VoiceInterviewMessageEntity.MESSAGE_TYPE_SUMMARY,
              after, windowMin, PageRequest.of(0, batchSize));
    }

    // 5. Compressed: Torns = sending + windows, covered Turns persistent 0 (converted to Loader completed)
    List<VoiceInterviewMessageEntity> turns = new ArrayList<>(pending);
    turns.addAll(recent);
    var compressed = compressor.compress(turns, cachedSummary, 0, llmProvider);

    // 6. Persistence of the advanced boundary (LLLM completed in press, in save SummerRow)
    if (compressed.changed() && compressed.summary() != null && !compressed.summary().isBlank()
        && compressed.coveredTurns() > 0) {
      int newBoundary = turns.get(compressed.coveredTurns() - 1).getSequenceNum();
      try {
        interviewService.saveSummaryRow(sessionId, compressed.summary(), newBoundary);
      } catch (Exception e) {
        log.warn("Failed to perpetuate context summary (without prejudice to this response), session {}", sessionId, e);
      }
    }

    List<String> history = new ArrayList<>();
    if (compressed.summary() != null && !compressed.summary().isBlank()) {
      history.add("Conversation summary: " + compressed.summary());
    }
    history.addAll(compressor.formatRecent(compressed.recent()));
    return history;
  }

  /**
   * The old SUMMARY line: moved to the old South China Club,
   * Position the boundary of the original N N message with OFFSET/LIMIT1 and write back.
   */
  private Integer migrateLegacyBoundary(Long sessionIdLong, Integer legacySequenceNum) {
    int coveredTurns = legacySequenceNum != null
        ? Math.max(0, -legacySequenceNum - 1) : 0;
    if (coveredTurns <= 0) {
      return 0;
    }
    VoiceInterviewMessageEntity nth = messageRepository
        .findBySessionIdAndMessageTypeNotOrderBySequenceNumAsc(
            sessionIdLong, VoiceInterviewMessageEntity.MESSAGE_TYPE_SUMMARY,
            PageRequest.of(coveredTurns - 1, 1))
        .stream()
        .findFirst()
        .orElse(null);
    if (nth == null || nth.getSequenceNum() == null) {
      log.warn("The old abstract border migration failed to locate, retreating the boundary 0: sessionId={}", sessionIdLong);
      return 0;
    }
    return nth.getSequenceNum();
  }

  /**
   * Summary failure/loading downgrade when abnormal: Only the nearest window (seed still has a boundary) is taken and not the full amount is restored.
   */
  private List<String> loadWindowOnly(String sessionId) {
    Long sessionIdLong = Long.parseLong(sessionId);
    int windowSize = properties.getContextCompression().getWindowSize();
    List<VoiceInterviewMessageEntity> recentDesc = messageRepository
        .findBySessionIdAndMessageTypeNotOrderBySequenceNumDesc(
            sessionIdLong, VoiceInterviewMessageEntity.MESSAGE_TYPE_SUMMARY,
            PageRequest.of(0, windowSize));
    List<VoiceInterviewMessageEntity> recent = new ArrayList<>(recentDesc);
    java.util.Collections.reverse(recent);
    return new ArrayList<>(compressor.formatRecentWithinBudget(recent));
  }

  /**
   * Full branch (locally only): behavior is consistent with the old getHistory full path.
   */
  private List<String> loadUncompressed(String sessionId) {
    List<VoiceInterviewMessageEntity> turns = interviewService.getConversationHistory(sessionId);
    return new ArrayList<>(compressor.formatRecent(turns));
  }
}
