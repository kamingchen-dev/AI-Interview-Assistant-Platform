package interview.guide.modules.knowledgebase.service;

import interview.guide.common.constant.AsyncTaskStreamConstants;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionEntity;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionStatus;
import interview.guide.modules.knowledgebase.model.QuestionGenStatus;
import interview.guide.modules.knowledgebase.model.QuestionGenStatusResponse;
import interview.guide.modules.knowledgebase.model.QuestionGenerationConfig;
import interview.guide.modules.knowledgebase.model.VectorStatus;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseQuestionRepository;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * The boundaries of the affairs in which the knowledge base is created.
 */
@Service
@RequiredArgsConstructor
public class QuestionGenerationStateService {

  public static final String SAFE_FAILURE_MESSAGE = "Question generation failed. Try again.";

  private final KnowledgeBaseRepository knowledgeBaseRepository;
  private final KnowledgeBaseQuestionRepository questionRepository;
  private final ObjectMapper objectMapper;

  @Transactional(rollbackFor = Exception.class)
  public QuestionGenStatusResponse createTask(
      Long knowledgeBaseId,
      QuestionGenerationConfig config
  ) {
    KnowledgeBaseEntity kb = lockKnowledgeBase(knowledgeBaseId);
    if (kb.getVectorStatus() != VectorStatus.COMPLETED) {
      throw new BusinessException(ErrorCode.BAD_REQUEST, "Knowledge base has not been quantified");
    }
    if (isActive(kb.getQuestionGenStatus())) {
      throw new BusinessException(ErrorCode.BAD_REQUEST, "Question generation is already in progress.");
    }

    LocalDateTime now = LocalDateTime.now();
    kb.setQuestionGenTaskId(UUID.randomUUID().toString());
    kb.setQuestionGenAttemptId(null);
    kb.setQuestionGenRetryCount(0);
    kb.setQuestionGenStatus(QuestionGenStatus.QUEUED);
    kb.setQuestionGenConfig(writeConfig(config));
    kb.setQuestionGenError(null);
    kb.setQuestionGenMessage(null);
    kb.setQuestionGenSavedCount(0);
    kb.setQuestionGenSkippedCount(0);
    kb.setQuestionGenUpdatedAt(now);
    knowledgeBaseRepository.save(kb);
    return toResponse(kb, config);
  }

  @Transactional(readOnly = true)
  public QuestionGenStatusResponse getStatus(Long knowledgeBaseId) {
    KnowledgeBaseEntity kb = knowledgeBaseRepository.findById(knowledgeBaseId)
        .orElseThrow(() -> new BusinessException(ErrorCode.KNOWLEDGE_BASE_NOT_FOUND));
    return toResponse(kb, readConfigOrNull(kb.getQuestionGenConfig()));
  }

  @Transactional(readOnly = true)
  public QuestionGenerationConfig getConfig(Long knowledgeBaseId, String taskId) {
    KnowledgeBaseEntity kb = knowledgeBaseRepository.findById(knowledgeBaseId)
        .orElseThrow(() -> new BusinessException(ErrorCode.KNOWLEDGE_BASE_NOT_FOUND));
    if (!taskId.equals(kb.getQuestionGenTaskId())) {
      throw new BusinessException(ErrorCode.BAD_REQUEST, "Title Generation Job Failed");
    }
    QuestionGenerationConfig config = readConfigOrNull(kb.getQuestionGenConfig());
    if (config == null) {
      throw new BusinessException(ErrorCode.INTERNAL_ERROR, "The title generation configuration does not exist");
    }
    return config;
  }

  @Transactional(rollbackFor = Exception.class)
  public boolean tryMarkProcessing(
      Long knowledgeBaseId, String taskId, String attemptId, int retryCount
  ) {
    KnowledgeBaseEntity kb = lockKnowledgeBaseOrNull(knowledgeBaseId);
    if (!matches(kb, taskId, QuestionGenStatus.QUEUED)
        || retryCount < kb.getQuestionGenRetryCount()
        || retryCount > AsyncTaskStreamConstants.MAX_RETRY_COUNT) {
      return false;
    }
    // The old news that is late cannot be returned to the number of times it has been permanently sustained.
    kb.setQuestionGenRetryCount(retryCount);
    kb.setQuestionGenAttemptId(Objects.requireNonNull(attemptId));
    kb.setQuestionGenStatus(QuestionGenStatus.PROCESSING);
    kb.setQuestionGenError(null);
    kb.setQuestionGenUpdatedAt(LocalDateTime.now());
    return true;
  }

  @Transactional(rollbackFor = Exception.class)
  public boolean resetForRetry(Long knowledgeBaseId, String taskId, String attemptId) {
    KnowledgeBaseEntity kb = lockKnowledgeBaseOrNull(knowledgeBaseId);
    return ownsClaim(kb, taskId, attemptId) && requeueOrFail(kb);
  }

  private boolean requeueOrFail(KnowledgeBaseEntity kb) {
    if (kb.getQuestionGenRetryCount() >= AsyncTaskStreamConstants.MAX_RETRY_COUNT) {
      fail(kb);
      return false;
    }
    kb.setQuestionGenRetryCount(kb.getQuestionGenRetryCount() + 1);
    kb.setQuestionGenAttemptId(null);
    kb.setQuestionGenStatus(QuestionGenStatus.QUEUED);
    kb.setQuestionGenUpdatedAt(LocalDateTime.now());
    return true;
  }

  @Transactional(rollbackFor = Exception.class)
  public boolean markFailed(Long knowledgeBaseId, String taskId, String attemptId) {
    KnowledgeBaseEntity kb = lockKnowledgeBaseOrNull(knowledgeBaseId);
    if (!ownsClaim(kb, taskId, attemptId)) {
      return false;
    }
    fail(kb);
    return true;
  }

  private void fail(KnowledgeBaseEntity kb) {
    kb.setQuestionGenAttemptId(null);
    kb.setQuestionGenStatus(QuestionGenStatus.FAILED);
    kb.setQuestionGenError(SAFE_FAILURE_MESSAGE);
    kb.setQuestionGenUpdatedAt(LocalDateTime.now());
  }

  @Transactional(rollbackFor = Exception.class)
  public boolean replaceQuestionsAndComplete(
      Long knowledgeBaseId,
      String taskId,
      String attemptId,
      List<KnowledgeBaseQuestionEntity> questions,
      int skippedCount
  ) {
    KnowledgeBaseEntity kb = lockKnowledgeBaseOrNull(knowledgeBaseId);
    if (!ownsClaim(kb, taskId, attemptId)) {
      return false;
    }

    questions.forEach(question -> question.setKnowledgeBase(kb));
    questionRepository.deleteByKnowledgeBaseAndStatus(knowledgeBaseId, KnowledgeBaseQuestionStatus.DRAFT);
    questionRepository.saveAll(questions);

    int savedCount = questions.size();
    String message = skippedCount > 0
        ? String.format("Generated %d Questions, skip %d Repeat", savedCount, skippedCount)
        : String.format("Generated %d The title", savedCount);
    kb.setQuestionGenAttemptId(null);
    kb.setQuestionGenStatus(QuestionGenStatus.COMPLETED);
    kb.setQuestionGenError(null);
    kb.setQuestionGenMessage(message);
    kb.setQuestionGenSavedCount(savedCount);
    kb.setQuestionGenSkippedCount(skippedCount);
    kb.setQuestionGenUpdatedAt(LocalDateTime.now());
    return true;
  }

  @Transactional(rollbackFor = Exception.class)
  public OptionalInt recoverIfStale(
      Long knowledgeBaseId,
      String taskId,
      QuestionGenStatus expectedStatus,
      LocalDateTime threshold
  ) {
    KnowledgeBaseEntity kb = lockKnowledgeBaseOrNull(knowledgeBaseId);
    if (!isActive(expectedStatus) || !matches(kb, taskId, expectedStatus)
        || !isStale(kb.getQuestionGenUpdatedAt(), threshold)) {
      return OptionalInt.empty();
    }
    // The number of retests is consumed only after the implementation has been overtaken, and the information received is not repeated by simply making a supplement.
    if (expectedStatus == QuestionGenStatus.QUEUED) {
      kb.setQuestionGenUpdatedAt(LocalDateTime.now());
    } else if (!requeueOrFail(kb)) {
      return OptionalInt.empty();
    }
    return OptionalInt.of(kb.getQuestionGenRetryCount());
  }

  private KnowledgeBaseEntity lockKnowledgeBase(Long knowledgeBaseId) {
    return knowledgeBaseRepository.findByIdForUpdate(knowledgeBaseId)
        .orElseThrow(() -> new BusinessException(ErrorCode.KNOWLEDGE_BASE_NOT_FOUND));
  }

  private KnowledgeBaseEntity lockKnowledgeBaseOrNull(Long knowledgeBaseId) {
    return knowledgeBaseRepository.findByIdForUpdate(knowledgeBaseId).orElse(null);
  }

  private boolean matches(
      KnowledgeBaseEntity kb,
      String taskId,
      QuestionGenStatus expectedStatus
  ) {
    return kb != null
        && taskId.equals(kb.getQuestionGenTaskId())
        && kb.getQuestionGenStatus() == expectedStatus;
  }

  private boolean ownsClaim(KnowledgeBaseEntity kb, String taskId, String attemptId) {
    return matches(kb, taskId, QuestionGenStatus.PROCESSING)
        && attemptId != null && attemptId.equals(kb.getQuestionGenAttemptId());
  }

  private boolean isActive(QuestionGenStatus status) {
    return status == QuestionGenStatus.QUEUED || status == QuestionGenStatus.PROCESSING;
  }

  private boolean isStale(LocalDateTime updatedAt, LocalDateTime threshold) {
    return updatedAt == null || updatedAt.isBefore(threshold);
  }

  private String writeConfig(QuestionGenerationConfig config) {
    try {
      return objectMapper.writeValueAsString(config);
    } catch (JacksonException e) {
      throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to create configuration for serialize title", e);
    }
  }

  private QuestionGenerationConfig readConfigOrNull(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return objectMapper.readValue(value, QuestionGenerationConfig.class);
    } catch (JacksonException e) {
      throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to resolve title generation configuration", e);
    }
  }

  private QuestionGenStatusResponse toResponse(
      KnowledgeBaseEntity kb,
      QuestionGenerationConfig config
  ) {
    return new QuestionGenStatusResponse(
        kb.getId(),
        kb.getQuestionGenStatus() == null ? QuestionGenStatus.NONE : kb.getQuestionGenStatus(),
        kb.getQuestionGenTaskId(),
        config,
        kb.getQuestionGenSavedCount() == null ? 0 : kb.getQuestionGenSavedCount(),
        kb.getQuestionGenSkippedCount() == null ? 0 : kb.getQuestionGenSkippedCount(),
        kb.getQuestionGenMessage(),
        kb.getQuestionGenError(),
        kb.getQuestionGenUpdatedAt()
    );
  }
}
