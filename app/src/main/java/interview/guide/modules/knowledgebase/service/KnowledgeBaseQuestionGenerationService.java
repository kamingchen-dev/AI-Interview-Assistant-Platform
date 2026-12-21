package interview.guide.modules.knowledgebase.service;

import interview.guide.common.ai.LlmProviderRegistry;
import interview.guide.common.ai.PromptSanitizer;
import interview.guide.common.ai.PromptSecurityConstants;
import interview.guide.common.ai.StructuredOutputInvoker;
import interview.guide.common.constant.CommonConstants.InterviewDefaults;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.log.ErrorLogSanitizer;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionEntity;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionFollowUpDTO;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionStatus;
import interview.guide.modules.knowledgebase.model.QuestionGenerationConfig;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseQuestionRepository;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseRepository;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseQuestionRepository.CategoryCount;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Knowledge base problem accompanimental generation service
 * Called by QuestionGenstreamConsumer, responsible for actual LLM generation and sustainability of results.
 * LLM calls are not in the business; removing old issues and preserving new ones are done in the same smallest business.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseQuestionGenerationService {

  private static final int RETRIEVAL_TOP_K = 12;
  private static final int RETRIEVAL_QUERY_TOP_K = 4;
  private static final int MAX_CONTEXT_CHARS = 5000;

  private final KnowledgeBaseRepository knowledgeBaseRepository;
  private final KnowledgeBaseQuestionRepository questionRepository;
  private final KnowledgeBaseVectorService vectorService;
  private final LlmProviderRegistry llmProviderRegistry;
  private final StructuredOutputInvoker structuredOutputInvoker;
  private final PromptSanitizer promptSanitizer;
  private final QuestionGenerationStateService stateService;
  private final ObjectMapper objectMapper;

  @Value("classpath:prompts/knowledgebase-question-generation-system.st")
  private Resource systemPromptResource;

  @Value("classpath:prompts/knowledgebase-question-generation-user.st")
  private Resource userPromptResource;

  private final BeanOutputConverter<QuestionListDTO> outputConverter =
      new BeanOutputConverter<>(QuestionListDTO.class);

  record QuestionListDTO(List<QuestionDTO> questions) {}

  record QuestionDTO(
      String category,
      String type,
      String question,
      String topicSummary,
      String referenceAnswer,
      List<String> keyPoints,
      String scoringRubric,
      List<KnowledgeBaseQuestionFollowUpDTO> followUps
  ) {}

  private record GenerationBatch(
      List<KnowledgeBaseQuestionEntity> questions,
      int skippedCount
  ) {
  }

  /**
   * Implementation problem generation (by Consumer, not in business)
   * Process: Verify  Search context  Call LLM  Replace old questions and save new questions (small matter)
   */
  public void executeGeneration(
      Long kbId,
      String taskId,
      String attemptId,
      QuestionGenerationConfig config
  ) {
    KnowledgeBaseEntity kb = knowledgeBaseRepository.findById(kbId)
        .orElseThrow(() -> new BusinessException(ErrorCode.KNOWLEDGE_BASE_NOT_FOUND));

    // When the power of execution has changed, the search and model call is avoided.
    if (!taskId.equals(kb.getQuestionGenTaskId()) || !attemptId.equals(kb.getQuestionGenAttemptId())) {
      log.info("Executory power expired, relinquishment generated: kbID={}, taskId={}, attemptId={}", kbId, taskId, attemptId);
      return;
    }

    String normalizedDifficulty = normalizeDifficulty(config.difficulty());
    int normalizedFollowUp = Math.max(0, Math.min(config.followUpCount(), 5));
    int normalizedCategoryLimit = Math.max(1, Math.min(config.categoryLimit(), 5));

    // 1. Search context (not in business)
    String context = buildGenerationContext(kb);

    // 2. Call LLM (not in business)
    ChatClient chatClient = llmProviderRegistry.getPlainChatClient(config.llmProvider());
    QuestionListDTO generated = callLlm(kb, chatClient, normalizedDifficulty,
        Math.max(1, config.questionCount()), normalizedFollowUp, normalizedCategoryLimit, context);

    // 3. Verify Generating Results
    if (generated == null || generated.questions() == null || generated.questions().isEmpty()) {
      throw new BusinessException(ErrorCode.INTERVIEW_QUESTION_GENERATION_FAILED, "Knowledge bank generation results are empty");
    }

    // 4. Build entity list (not in business)
    GenerationBatch batch =
        buildEntities(kb, normalizedDifficulty, context, normalizedFollowUp, generated);
    if (batch.questions().isEmpty()) {
      throw new BusinessException(ErrorCode.INTERVIEW_QUESTION_GENERATION_FAILED, "No effective topic for the knowledge base.");
    }

    // 5. Verify current task, replace title and update completion status in a small matter
    boolean completed = stateService.replaceQuestionsAndComplete(
        kbId, taskId, attemptId, batch.questions(), batch.skippedCount());
    if (!completed) {
      log.info("The title generation task has been replaced and the old result discarded: kbID={}, taskId={}", kbId, taskId);
      return;
    }

    log.info("Knowledge bank problem accompanied: kbID={}, taskId={}, attemptId={}, count={}",
        kbId, taskId, attemptId, batch.questions().size());
  }

  private QuestionListDTO callLlm(
      KnowledgeBaseEntity kb,
      ChatClient chatClient,
      String difficulty,
      int questionCount,
      int followUpCount,
      int categoryLimit,
      String context
  ) {
    try {
      String systemPrompt = loadTemplate(systemPromptResource).render()
          + "\n\n"
          + outputConverter.getFormat();
      String userPrompt = loadTemplate(userPromptResource)
          .render(Map.of(
              "knowledgeBaseName", promptSanitizer.sanitize(kb.getName()),
              "difficulty", difficulty,
              "questionCount", questionCount,
              "followUpCount", followUpCount,
              "categoryLimit", categoryLimit,
              "existingCategories", promptSanitizer.sanitize(
                  buildExistingCategorySection(kb.getId())),
              "existingQuestions", promptSanitizer.sanitize(
                  buildExistingQuestionSection(kb.getId(), difficulty)),
              "context", PromptSecurityConstants.DATA_BOUNDARY_INSTRUCTION + "\n"
                  + promptSanitizer.wrapWithDelimiters("knowledge-base",
                      promptSanitizer.sanitize(context))
          ));

      return structuredOutputInvoker.invoke(
          chatClient,
          systemPrompt,
          userPrompt,
          outputConverter,
          ErrorCode.INTERVIEW_QUESTION_GENERATION_FAILED,
          "Failed to generate knowledge base:",
          "Knowledge bank theme-generation",
          log
      );
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      log.error("The knowledge base theme bank generated LLM calls failed: kbID={}, error={}", kb.getId(),
          ErrorLogSanitizer.summarize(e), ErrorLogSanitizer.forLogging(e));
      throw new BusinessException(ErrorCode.INTERVIEW_QUESTION_GENERATION_FAILED,
          "Failed to generate knowledge base theme");
    }
  }

  private GenerationBatch buildEntities(
      KnowledgeBaseEntity kb,
      String difficulty,
      String sourceContext,
      int followUpCount,
      QuestionListDTO generated
  ) {
    List<KnowledgeBaseQuestionEntity> entities = new ArrayList<>();
    Set<String> batchKeys = new LinkedHashSet<>();
    int skippedCount = 0;
    for (QuestionDTO dto : generated.questions()) {
      if (dto == null || dto.question() == null || dto.question().isBlank()) {
        skippedCount += 1;
        continue;
      }
      String rawQuestion = dto.question().trim();
      String key = normalizeQuestionKey(rawQuestion);
      if (!batchKeys.add(key)) {
        skippedCount += 1;
        continue;
      }
      String category = normalizeCategory(dto.category(), kb.getName());
      KnowledgeBaseQuestionEntity entity = new KnowledgeBaseQuestionEntity();
      entity.setKnowledgeBase(kb);
      entity.setSkillId(KnowledgeBaseQuestionEntity.DEFAULT_SKILL_ID);
      entity.setDifficulty(difficulty);
      entity.setType(trimToNull(dto.type()));
      entity.setCategory(category);
      entity.setQuestion(rawQuestion);
      entity.setTopicSummary(trimToNull(dto.topicSummary()));
      entity.setReferenceAnswer(trimToNull(dto.referenceAnswer()));
      entity.setKeyPointsJson(writeStringList(dto.keyPoints()));
      entity.setScoringRubric(trimToNull(dto.scoringRubric()));
      entity.setFollowUpsJson(writeFollowUps(dto.followUps(), followUpCount));
      entity.setSourceContext(sourceContext);
      entity.setKbContentHash(kb.getFileHash());
      entity.setStatus(KnowledgeBaseQuestionStatus.DRAFT);
      entities.add(entity);
    }
    return new GenerationBatch(entities, skippedCount);
  }

  private String buildGenerationContext(KnowledgeBaseEntity kb) {
    List<Document> docs = new ArrayList<>();
    Set<String> seenTexts = new LinkedHashSet<>();
    for (String query : buildGenerationQueries()) {
      List<Document> hits = vectorService.similaritySearch(
          query, List.of(kb.getId()), RETRIEVAL_QUERY_TOP_K, 0);
      for (Document doc : hits) {
        String text = doc.getText();
        if (text == null || text.isBlank() || !seenTexts.add(text.trim())) {
          continue;
        }
        docs.add(doc);
        if (docs.size() >= RETRIEVAL_TOP_K) {
          break;
        }
      }
      if (docs.size() >= RETRIEVAL_TOP_K) {
        break;
      }
    }
    if (docs.isEmpty()) {
      throw new BusinessException(ErrorCode.KNOWLEDGE_BASE_QUERY_FAILED,
          "The knowledge base did not retrieve content that could be used to generate the topic");
    }
    String context = docs.stream()
        .map(Document::getText)
        .collect(Collectors.joining("\n\n---\n\n"));
    return context.length() <= MAX_CONTEXT_CHARS
        ? context
        : context.substring(0, MAX_CONTEXT_CHARS) + "\n... (excerpts truncated)";
  }

  private List<String> buildGenerationQueries() {
    return List.of(
        "Core concepts Definitions Background Principles",
        "Key processes Steps Methodology Work mechanisms",
        "Rule constraints Conditions Border exceptions Restrictions",
        "Typical cases, common problems, application scenes, best practices."
    );
  }

  private String buildExistingCategorySection(Long knowledgeBaseId) {
    List<CategoryCount> categories = questionRepository.findCategoryCounts(knowledgeBaseId);
    if (categories.isEmpty()) {
      return "None";
    }
    return categories.stream()
        .limit(10)
        .map(c -> "- " + c.getCategory() + " (" + c.getCount() + " questions)")
        .collect(Collectors.joining("\n"));
  }

  private String buildExistingQuestionSection(Long knowledgeBaseId, String difficulty) {
    List<String> questions = questionRepository
        .findTop20ByKnowledgeBase_IdAndDifficultyOrderByUpdatedAtDesc(knowledgeBaseId, difficulty)
        .stream()
        .map(KnowledgeBaseQuestionEntity::getQuestion)
        .filter(question -> question != null && !question.isBlank())
        .map(question -> "- " + question.trim())
        .toList();
    return questions.isEmpty() ? "No topics available" : String.join("\n", questions);
  }

  private PromptTemplate loadTemplate(Resource resource) throws IOException {
    try (var input = resource.getInputStream()) {
      String content = new String(input.readAllBytes(), StandardCharsets.UTF_8);
      return new PromptTemplate(content);
    }
  }

  private String normalizeDifficulty(String difficulty) {
    if (difficulty == null || difficulty.isBlank()) {
      return InterviewDefaults.DIFFICULTY;
    }
    return difficulty.trim();
  }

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

  private String normalizeQuestionKey(String question) {
    if (question == null) {
      return "";
    }
    String normalized = Normalizer.normalize(question, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    StringBuilder sb = new StringBuilder(normalized.length());
    for (int i = 0; i < normalized.length(); i += 1) {
      char ch = normalized.charAt(i);
      if (Character.isLetterOrDigit(ch)) {
        sb.append(ch);
      }
    }
    return sb.toString();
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

  private String writeFollowUps(
      List<KnowledgeBaseQuestionFollowUpDTO> values,
      int followUpCount
  ) {
    try {
      List<KnowledgeBaseQuestionFollowUpDTO> sanitized = values == null ? List.of() : values.stream()
          .filter(value -> value != null && value.question() != null && !value.question().isBlank())
          .map(value -> new KnowledgeBaseQuestionFollowUpDTO(
              value.question().trim(),
              trimToNull(value.referenceAnswer()),
              value.keyPoints() == null ? List.of() : value.keyPoints().stream()
                  .filter(item -> item != null && !item.isBlank())
                  .map(String::trim)
                  .toList(),
              trimToNull(value.scoringRubric())
          ))
          .limit(followUpCount)
          .toList();
      return objectMapper.writeValueAsString(sanitized);
    } catch (JacksonException e) {
      throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Sequencing of fields failed", e);
    }
  }
}
