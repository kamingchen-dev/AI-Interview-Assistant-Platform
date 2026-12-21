package interview.guide.modules.knowledgebase.service;

import interview.guide.common.constant.CommonConstants.InterviewDefaults;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.modules.interview.model.InterviewQuestionDTO;
import interview.guide.modules.interview.model.InterviewSessionDTO;
import interview.guide.modules.interview.service.InterviewSessionService;
import interview.guide.modules.knowledgebase.model.CreateKnowledgeBaseInterviewRequest;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseInterviewCapacityResponse;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseInterviewCapacityResponse.CategoryOption;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseInterviewCapacityResponse.FollowUpOption;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionEntity;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionFollowUpDTO;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionStatus;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseQuestionRepository;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseInterviewService {

  private static final int MAX_FOLLOW_UP_COUNT = 5;

  private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {
  };
  private static final TypeReference<List<KnowledgeBaseQuestionFollowUpDTO>> FOLLOW_UP_LIST_TYPE =
      new TypeReference<>() {
      };

  private final KnowledgeBaseRepository knowledgeBaseRepository;
  private final KnowledgeBaseQuestionRepository questionRepository;
  private final InterviewSessionService interviewSessionService;
  private final ObjectMapper objectMapper;

  private record QuestionSource(KnowledgeBaseQuestionEntity question,
                                List<String> keyPoints,
                                List<KnowledgeBaseQuestionFollowUpDTO> followUps) {
  }

  public InterviewSessionDTO createSession(CreateKnowledgeBaseInterviewRequest request) {
    knowledgeBaseRepository.findById(request.knowledgeBaseId())
        .orElseThrow(() -> new BusinessException(ErrorCode.KNOWLEDGE_BASE_NOT_FOUND));

    String category = trimToNull(request.category());
    String difficulty = normalizeDifficulty(request.difficulty());
    int mainCount = request.mainQuestionCount();
    int followUpCount = request.followUpCount();

    List<KnowledgeBaseQuestionEntity> raw = selectActiveQuestions(
        request.knowledgeBaseId(), category, difficulty);

    List<QuestionSource> candidates = toQuestionSources(raw).stream()
        .filter(source -> source.followUps().size() >= followUpCount)
        .toList();

    if (candidates.size() < mainCount) {
      throw new BusinessException(
          ErrorCode.INTERVIEW_QUESTION_INSUFFICIENT,
          buildInsufficientMessage(
              mainCount, candidates.size(), category, difficulty, followUpCount)
      );
    }

    List<QuestionSource> selected = new ArrayList<>(candidates);
    Collections.shuffle(selected);
    List<InterviewQuestionDTO> questions =
        buildQuestions(selected.subList(0, mainCount), followUpCount);

    log.info("Create knowledge base interview: kbID={}, category={}, difficulty={}, mainQuestions={}, totalQuestions={}",
        request.knowledgeBaseId(), category, difficulty, mainCount, questions.size());

    // Scillild no longer has business meaning, returns to interview session forms with default values
    return interviewSessionService.createSessionFromQuestions(
        questions,
        request.llmProvider(),
        KnowledgeBaseQuestionEntity.DEFAULT_SKILL_ID,
        difficulty,
        request.knowledgeBaseId(),
        category
    );
  }

  public KnowledgeBaseInterviewCapacityResponse getCapacity(
      Long knowledgeBaseId,
      String category,
      String difficulty,
      int mainQuestionCount
  ) {
    knowledgeBaseRepository.findById(knowledgeBaseId)
        .orElseThrow(() -> new BusinessException(ErrorCode.KNOWLEDGE_BASE_NOT_FOUND));

    String normalizedCategory = trimToNull(category);
    String normalizedDifficulty = normalizeDifficulty(difficulty);
    List<QuestionSource> allSources = toQuestionSources(selectActiveQuestions(
        knowledgeBaseId, null, normalizedDifficulty));
    List<QuestionSource> scopedSources = allSources.stream()
        .filter(source -> normalizedCategory == null
            || normalizedCategory.equals(source.question().getCategory()))
        .toList();

    List<CategoryOption> categories = calculateCategoryOptions(allSources);
    List<FollowUpOption> followUpOptions = IntStream.rangeClosed(0, MAX_FOLLOW_UP_COUNT)
        .mapToObj(count -> {
          int availableCount = (int) scopedSources.stream()
              .filter(source -> source.followUps().size() >= count)
              .count();
          return new FollowUpOption(
              count,
              availableCount,
              mainQuestionCount > 0 && availableCount >= mainQuestionCount
          );
        })
        .toList();

    return new KnowledgeBaseInterviewCapacityResponse(
        knowledgeBaseId,
        normalizedCategory,
        normalizedDifficulty,
        mainQuestionCount,
        categories,
        followUpOptions
    );
  }

  /**
   * Filter the question with the captory.
   * Cutegory screens all directions during the time.
   */
  private List<KnowledgeBaseQuestionEntity> selectActiveQuestions(
      Long knowledgeBaseId, String category, String difficulty) {
    if (category == null) {
      return questionRepository.findByKnowledgeBase_IdAndDifficultyAndStatusOrderByUpdatedAtDesc(
          knowledgeBaseId, difficulty, KnowledgeBaseQuestionStatus.ACTIVE);
    }
    return questionRepository.findByKnowledgeBase_IdAndDifficultyAndCategoryAndStatusOrderByUpdatedAtDesc(
        knowledgeBaseId, difficulty, category, KnowledgeBaseQuestionStatus.ACTIVE);
  }

  private List<InterviewQuestionDTO> buildQuestions(List<QuestionSource> selected, int followUpCount) {
    List<InterviewQuestionDTO> questions = new ArrayList<>();
    for (QuestionSource source : selected) {
      KnowledgeBaseQuestionEntity entity = source.question();
      int mainIndex = questions.size();
      questions.add(InterviewQuestionDTO.fromQuestionBank(
          mainIndex,
          entity.getQuestion(),
          defaultString(entity.getType(), "KNOWLEDGE_BASE"),
          defaultString(entity.getCategory(), "Knowledge Base"),
          entity.getTopicSummary(),
          entity.getReferenceAnswer(),
          source.keyPoints(),
          entity.getScoringRubric(),
          entity.getSourceContext()
      ));

      // Randomly picked up in available question tanks, avoids asking the same team at each interview
      List<KnowledgeBaseQuestionFollowUpDTO> picked = pickFollowUps(source.followUps(), followUpCount);
      for (KnowledgeBaseQuestionFollowUpDTO followUp : picked) {
        questions.add(new InterviewQuestionDTO(
            questions.size(),
            followUp.question(),
            defaultString(entity.getType(), "KNOWLEDGE_BASE"),
            defaultString(entity.getCategory(), "Knowledge base follow-up"),
            entity.getTopicSummary(),
            null,
            null,
            null,
            true,
            mainIndex,
            followUp.referenceAnswer(),
            followUp.keyPoints(),
            followUp.scoringRubric(),
            entity.getSourceContext()
        ));
      }
    }
    return questions;
  }

  /**
   * The pool is randomly selected from the hard count and is refused to continue assembly when the capacity is insufficient.
   * Use Fisher-Yates for local shuffling, avoiding changing the original list order.
   */
  private List<KnowledgeBaseQuestionFollowUpDTO> pickFollowUps(
      List<KnowledgeBaseQuestionFollowUpDTO> pool, int count) {
    if (count <= 0) {
      return List.of();
    }
    if (pool == null || pool.size() < count) {
      throw new BusinessException(
          ErrorCode.INTERVIEW_QUESTION_INSUFFICIENT,
          "The pool changed during the assembly interview and it can't be extracted strictly " + count + " A question."
      );
    }
    int n = count;
    if (n == pool.size()) {
      return new ArrayList<>(pool);
    }
    List<KnowledgeBaseQuestionFollowUpDTO> copy = new ArrayList<>(pool);
    ThreadLocalRandom random = ThreadLocalRandom.current();
    for (int i = 0; i < n; i += 1) {
      int j = random.nextInt(i, copy.size());
      KnowledgeBaseQuestionFollowUpDTO tmp = copy.get(i);
      copy.set(i, copy.get(j));
      copy.set(j, tmp);
    }
    return copy.subList(0, n);
  }

  private List<QuestionSource> toQuestionSources(List<KnowledgeBaseQuestionEntity> questions) {
    return questions.stream()
        .map(question -> new QuestionSource(
            question,
            readStringList(question.getKeyPointsJson()),
            readUsableFollowUps(question.getFollowUpsJson())
        ))
        .filter(source -> QuestionReadiness.hasMaterials(source.question().getQuestion(),
            source.question().getReferenceAnswer(), source.keyPoints(), source.question().getScoringRubric()))
        .toList();
  }

  private List<CategoryOption> calculateCategoryOptions(List<QuestionSource> sources) {
    Map<String, Integer> counts = new LinkedHashMap<>();
    for (QuestionSource source : sources) {
      String category = trimToNull(source.question().getCategory());
      if (category != null) {
        counts.merge(category, 1, Integer::sum);
      }
    }
    return counts.entrySet().stream()
        .map(entry -> new CategoryOption(entry.getKey(), entry.getValue()))
        .sorted(Comparator.comparingInt(CategoryOption::availableQuestionCount).reversed()
            .thenComparing(CategoryOption::category))
        .toList();
  }

  private String buildInsufficientMessage(
      int requiredCount,
      int availableCount,
      String category,
      String difficulty,
      int followUpCount
  ) {
    String direction = category == null ? "All directions" : category;
    return "This interview needs " + requiredCount + " main questions, but only "
        + availableCount + " are available for " + direction + " (" + difficulty + "). "
        + "Each main question needs at least " + followUpCount + " follow-up questions.";
  }

  private List<String> readStringList(String value) {
    if (value == null || value.isBlank()) {
      return List.of();
    }
    try {
      return objectMapper.readValue(value, STRING_LIST_TYPE);
    } catch (JacksonException e) {
      log.warn("Failed to solve subject point: {}", e.getMessage());
      return List.of();
    }
  }

  private List<KnowledgeBaseQuestionFollowUpDTO> readUsableFollowUps(String value) {
    if (value == null || value.isBlank()) {
      return List.of();
    }
    try {
      List<KnowledgeBaseQuestionFollowUpDTO> followUps =
          objectMapper.readValue(value, FOLLOW_UP_LIST_TYPE);
      if (followUps == null) {
        return List.of();
      }
      return followUps.stream()
          .filter(followUp -> followUp != null
              && QuestionReadiness.hasMaterials(followUp.question(), followUp.referenceAnswer(),
                  followUp.keyPoints(), followUp.scoringRubric()))
          .map(followUp -> new KnowledgeBaseQuestionFollowUpDTO(
              followUp.question().trim(),
              followUp.referenceAnswer(),
              followUp.keyPoints(),
              followUp.scoringRubric()
          ))
          .toList();
    } catch (JacksonException e) {
      log.warn("Failed to parsing query: {}", e.getMessage());
      return List.of();
    }
  }

  private String normalizeDifficulty(String difficulty) {
    if (difficulty == null || difficulty.isBlank()) {
      return InterviewDefaults.DIFFICULTY;
    }
    return difficulty.trim();
  }

  private String trimToNull(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.trim();
  }

  private String defaultString(String value, String fallback) {
    if (value == null || value.isBlank()) {
      return fallback;
    }
    return value;
  }
}
