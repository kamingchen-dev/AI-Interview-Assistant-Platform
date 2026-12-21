package interview.guide.modules.knowledgebase.service;

import interview.guide.common.constant.CommonConstants.InterviewDefaults;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.modules.knowledgebase.listener.QuestionGenStreamProducer;
import interview.guide.modules.knowledgebase.model.CreateKnowledgeBaseQuestionRequest;
import interview.guide.modules.knowledgebase.model.GenerateKnowledgeBaseQuestionsRequest;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionDTO;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionEntity;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionFollowUpDTO;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionStatus;
import interview.guide.modules.knowledgebase.model.QuestionGenStatusResponse;
import interview.guide.modules.knowledgebase.model.QuestionGenerationConfig;
import interview.guide.modules.knowledgebase.model.UpdateKnowledgeBaseQuestionRequest;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseQuestionRepository;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseQuestionRepository.CategoryCount;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.Objects;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseQuestionService {

  private static final int DEFAULT_FOLLOW_UP_COUNT = 2;
  private static final int DEFAULT_CATEGORY_LIMIT = 3;
  private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {
  };
  private static final TypeReference<List<KnowledgeBaseQuestionFollowUpDTO>> FOLLOW_UP_LIST_TYPE =
      new TypeReference<>() {
      };

  private final KnowledgeBaseRepository knowledgeBaseRepository;
  private final KnowledgeBaseQuestionRepository questionRepository;
  private final ObjectMapper objectMapper;
  private final QuestionGenStreamProducer questionGenStreamProducer;
  private final QuestionGenerationStateService questionGenerationStateService;

  @Transactional(readOnly = true)
  public List<KnowledgeBaseQuestionDTO> listQuestions(Long knowledgeBaseId,
                                                      KnowledgeBaseQuestionStatus status,
                                                      String category,
                                                      String difficulty,
                                                      String keyword) {
    List<KnowledgeBaseQuestionEntity> questions = status == null
        ? questionRepository.findByKnowledgeBase_IdOrderByUpdatedAtDesc(knowledgeBaseId)
        : questionRepository.findByKnowledgeBase_IdAndStatusOrderByUpdatedAtDesc(knowledgeBaseId, status);
    String categoryFilter = trimToNull(category);
    String difficultyFilter = trimToNull(difficulty);
    String keywordFilter = trimToNull(keyword);
    return questions.stream()
        .filter(q -> categoryFilter == null || categoryFilter.equals(q.getCategory()))
        .filter(q -> difficultyFilter == null || difficultyFilter.equals(q.getDifficulty()))
        .filter(q -> keywordFilter == null || containsKeyword(q, keywordFilter))
        .map(this::toDTO)
        .toList();
  }

  /**
   * List the directions (including titles) that have occurred under a knowledge base, in the order of frequency of occurrence.
   * The selection of direction for front-end filters to pull down and start interviewing windows.
   */
  @Transactional(readOnly = true)
  public List<CategoryCount> listCategories(Long knowledgeBaseId) {
    return questionRepository.findCategoryCounts(knowledgeBaseId);
  }

  @Transactional(rollbackFor = Exception.class)
  public KnowledgeBaseQuestionDTO createQuestion(Long knowledgeBaseId,
                                                 CreateKnowledgeBaseQuestionRequest request) {
    KnowledgeBaseEntity kb = getKnowledgeBase(knowledgeBaseId);
    KnowledgeBaseQuestionEntity question = new KnowledgeBaseQuestionEntity();
    question.setKnowledgeBase(kb);
    applyCreateRequest(question, request);
    question.setKbContentHash(kb.getFileHash());
    question.setStatus(request.status() != null ? request.status() : KnowledgeBaseQuestionStatus.DRAFT);
    return saveReviewedQuestion(question);
  }

  @Transactional(rollbackFor = Exception.class)
  public KnowledgeBaseQuestionDTO updateQuestion(Long questionId, UpdateKnowledgeBaseQuestionRequest request) {
    KnowledgeBaseQuestionEntity question = getQuestion(questionId);
    if (request.difficulty() != null) {
      question.setDifficulty(normalizeDifficulty(request.difficulty()));
    }
    if (request.type() != null) {
      question.setType(trimToNull(request.type()));
    }
    if (request.category() != null) {
      if (request.category().isBlank()) {
        throw new BusinessException(ErrorCode.BAD_REQUEST, "The interview is not empty.");
      }
      question.setCategory(request.category().trim());
    }
    if (request.question() != null) {
      if (request.question().isBlank()) {
        throw new BusinessException(ErrorCode.BAD_REQUEST, "The subject cannot be empty.");
      }
      question.setQuestion(request.question().trim());
    }
    if (request.topicSummary() != null) {
      question.setTopicSummary(trimToNull(request.topicSummary()));
    }
    if (request.referenceAnswer() != null) {
      question.setReferenceAnswer(trimToNull(request.referenceAnswer()));
    }
    if (request.keyPoints() != null) {
      question.setKeyPointsJson(writeStringList(request.keyPoints()));
    }
    if (request.scoringRubric() != null) {
      question.setScoringRubric(trimToNull(request.scoringRubric()));
    }
    if (request.followUps() != null) {
      question.setFollowUpsJson(writeFollowUps(request.followUps()));
    }
    if (request.sourceContext() != null) {
      question.setSourceContext(trimToNull(request.sourceContext()));
    }
    if (request.status() != null) {
      question.setStatus(request.status());
    }
    return saveReviewedQuestion(question);
  }

  @Transactional(rollbackFor = Exception.class)
  public KnowledgeBaseQuestionDTO updateStatus(Long questionId, KnowledgeBaseQuestionStatus status) {
    KnowledgeBaseQuestionEntity question = getQuestion(questionId);
    question.setStatus(status);
    return saveReviewedQuestion(question);
  }

  @Transactional(rollbackFor = Exception.class)
  public void deleteQuestion(Long questionId) {
    if (!questionRepository.existsById(questionId)) {
      throw new BusinessException(ErrorCode.INTERVIEW_QUESTION_NOT_FOUND);
    }
    questionRepository.deleteById(questionId);
  }

  /**
   * Submit task for a step-by-step problem generation.
   * Verifys that knowledge is in stock and is in state permitting, updates it to QUEUED and then delivers the task to Redis Stream.
   */
  public QuestionGenStatusResponse submitGenerationTask(
      Long knowledgeBaseId,
      GenerateKnowledgeBaseQuestionsRequest request) {
    String difficulty = normalizeDifficulty(request.difficulty());
    int followUpCount = request.followUpCount() == null
        ? DEFAULT_FOLLOW_UP_COUNT
        : Math.max(0, Math.min(request.followUpCount(), 5));
    int categoryLimit = request.categoryLimit() == null
        ? DEFAULT_CATEGORY_LIMIT
        : Math.max(1, Math.min(request.categoryLimit(), 5));
    QuestionGenerationConfig config = new QuestionGenerationConfig(
        difficulty,
        Math.max(1, request.questionCount()),
        followUpCount,
        categoryLimit,
        trimToNull(request.llmProvider())
    );
    QuestionGenStatusResponse response =
        questionGenerationStateService.createTask(knowledgeBaseId, config);
    boolean sent = questionGenStreamProducer.sendGenerateTask(
        knowledgeBaseId, response.questionGenTaskId());
    return sent ? response : questionGenerationStateService.getStatus(knowledgeBaseId);
  }

  @Transactional(readOnly = true)
  public QuestionGenStatusResponse getGenerationStatus(Long knowledgeBaseId) {
    return questionGenerationStateService.getStatus(knowledgeBaseId);
  }

  private KnowledgeBaseQuestionDTO saveReviewedQuestion(KnowledgeBaseQuestionEntity question) {
    if (question.getStatus() == KnowledgeBaseQuestionStatus.ACTIVE) {
      QuestionReadiness.requirePublishable("The main question", question.getQuestion(),
          question.getReferenceAnswer(), readStringList(question.getKeyPointsJson()), question.getScoringRubric());
      List<KnowledgeBaseQuestionFollowUpDTO> followUps;
      try {
        followUps = question.getFollowUpsJson() == null ? List.of()
            : objectMapper.readValue(question.getFollowUpsJson(), FOLLOW_UP_LIST_TYPE);
      } catch (JacksonException e) {
        throw new BusinessException(ErrorCode.BAD_REQUEST, "Please fix the query list before enabling", e);
      }
      if (followUps == null) {
        throw new BusinessException(ErrorCode.BAD_REQUEST, "Please fix the query list before enabling");
      }
      for (int i = 0; i < followUps.size(); i++) {
        var item = followUps.get(i);
        String label = "Follow-up question " + (i + 1);
        if (item == null) {
          throw new BusinessException(ErrorCode.BAD_REQUEST, label + " does not contain an eligible question.");
        }
        QuestionReadiness.requirePublishable(label, item.question(), item.referenceAnswer(),
            item.keyPoints(), item.scoringRubric());
      }
    }
    return toDTO(questionRepository.save(question));
  }

  private void applyCreateRequest(KnowledgeBaseQuestionEntity question,
                                  CreateKnowledgeBaseQuestionRequest request) {
    question.setSkillId(KnowledgeBaseQuestionEntity.DEFAULT_SKILL_ID);
    question.setDifficulty(normalizeDifficulty(request.difficulty()));
    question.setType(trimToNull(request.type()));
    question.setCategory(normalizeCategory(request.category(), null));
    question.setQuestion(request.question().trim());
    question.setTopicSummary(trimToNull(request.topicSummary()));
    question.setReferenceAnswer(trimToNull(request.referenceAnswer()));
    question.setKeyPointsJson(writeStringList(request.keyPoints()));
    question.setScoringRubric(trimToNull(request.scoringRubric()));
    question.setFollowUpsJson(writeFollowUps(request.followUps()));
    question.setSourceContext(trimToNull(request.sourceContext()));
  }

  private KnowledgeBaseQuestionDTO toDTO(KnowledgeBaseQuestionEntity question) {
    // FK column is declared as "instable = false/updatable = false, save "not necessarily to be filled back;
    // Priority ID for associated entity (KnowledgeBase is in a permanent state after SaveAll), FK column only takes the lead
    Long knowledgeBaseId = question.getKnowledgeBase() != null && question.getKnowledgeBase().getId() != null
        ? question.getKnowledgeBase().getId()
        : question.getKnowledgeBaseId();
    return new KnowledgeBaseQuestionDTO(
        question.getId(),
        knowledgeBaseId,
        question.getKnowledgeBase() != null ? question.getKnowledgeBase().getName() : null,
        question.getSkillId(),
        question.getDifficulty(),
        question.getType(),
        question.getCategory(),
        question.getQuestion(),
        question.getTopicSummary(),
        question.getReferenceAnswer(),
        readStringList(question.getKeyPointsJson()),
        question.getScoringRubric(),
        readFollowUps(question.getFollowUpsJson()),
        question.getSourceContext(),
        question.getStatus(),
        question.getCreatedAt(),
        question.getUpdatedAt()
    );
  }

  private KnowledgeBaseEntity getKnowledgeBase(Long knowledgeBaseId) {
    return knowledgeBaseRepository.findById(knowledgeBaseId)
        .orElseThrow(() -> new BusinessException(ErrorCode.KNOWLEDGE_BASE_NOT_FOUND));
  }

  private KnowledgeBaseQuestionEntity getQuestion(Long questionId) {
    return questionRepository.findById(questionId)
        .orElseThrow(() -> new BusinessException(ErrorCode.INTERVIEW_QUESTION_NOT_FOUND));
  }

  private boolean containsKeyword(KnowledgeBaseQuestionEntity question, String keyword) {
    String lower = keyword.toLowerCase(Locale.ROOT);
    return contains(question.getQuestion(), lower)
        || contains(question.getReferenceAnswer(), lower)
        || contains(question.getScoringRubric(), lower)
        || contains(question.getTopicSummary(), lower)
        || contains(question.getCategory(), lower);
  }

  private boolean contains(String value, String keyword) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
  }

  private List<String> readStringList(String value) {
    if (value == null || value.isBlank()) {
      return List.of();
    }
    try {
      return objectMapper.readValue(value, STRING_LIST_TYPE);
    } catch (JacksonException e) {
      log.warn("Failed to parsing title string list: {}", e.getMessage());
      return List.of();
    }
  }

  private List<KnowledgeBaseQuestionFollowUpDTO> readFollowUps(String value) {
    if (value == null || value.isBlank()) {
      return List.of();
    }
    try {
      return objectMapper.readValue(value, FOLLOW_UP_LIST_TYPE);
    } catch (JacksonException e) {
      log.warn("Failed to parsing query list: {}", e.getMessage());
      return List.of();
    }
  }

  private String writeStringList(List<String> values) {
    try {
      List<String> sanitized = values == null ? List.of() : values.stream()
          .filter(value -> value != null && !value.isBlank())
          .map(String::trim)
          .toList();
      return objectMapper.writeValueAsString(sanitized);
    } catch (JacksonException e) {
      throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to sequence list of titles fields", e);
    }
  }

  private String writeFollowUps(List<KnowledgeBaseQuestionFollowUpDTO> values) {
    try {
      List<KnowledgeBaseQuestionFollowUpDTO> sanitized = values == null ? List.of() : values.stream()
          .filter(Objects::nonNull)
          .map(value -> new KnowledgeBaseQuestionFollowUpDTO(
              trimToNull(value.question()),
              trimToNull(value.referenceAnswer()),
              value.keyPoints() == null ? List.of() : value.keyPoints().stream()
                  .filter(item -> item != null && !item.isBlank())
                  .map(String::trim)
                  .toList(),
              trimToNull(value.scoringRubric())
          ))
          .toList();
      return objectMapper.writeValueAsString(sanitized);
    } catch (JacksonException e) {
      throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Sequencing of fields failed", e);
    }
  }

  private String normalizeDifficulty(String difficulty) {
    if (difficulty == null || difficulty.isBlank()) {
      return InterviewDefaults.DIFFICULTY;
    }
    return difficulty.trim();
  }

  /**
   * Normalized orientation: Model output is the bottom of the line.
   * - Use the name of the knowledge base when empty (to generate a scenario) or "unclassified" (to create a scene manually)
   * - Or we'll take the blanks off.
   */
  private String normalizeCategory(String category, String fallback) {
    if (category == null || category.isBlank()) {
      return fallback != null && !fallback.isBlank() ? fallback.trim() : "Uncategorized";
    }
    return category.trim();
  }

  private String trimToNull(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.trim();
  }

}
