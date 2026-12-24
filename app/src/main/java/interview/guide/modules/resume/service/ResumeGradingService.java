package interview.guide.modules.resume.service;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import interview.guide.common.ai.LlmProviderRegistry;
import interview.guide.common.ai.StructuredOutputInvoker;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.modules.interview.model.ResumeAnalysisResponse;
import interview.guide.modules.interview.model.ResumeAnalysisResponse.ScoreDetail;
import interview.guide.modules.interview.model.ResumeAnalysisResponse.Suggestion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.LogicalType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Generates and validates structured resume feedback with Spring AI. */
@Service
public class ResumeGradingService {

    private static final Logger log = LoggerFactory.getLogger(ResumeGradingService.class);
    private static final Set<String> SUGGESTION_PRIORITIES = Set.of("High", "Medium", "Low");

    private final LlmProviderRegistry llmProviderRegistry;
    private final PromptTemplate systemPromptTemplate;
    private final PromptTemplate userPromptTemplate;
    private final BeanOutputConverter<ResumeAnalysisResponseDTO> outputConverter;
    private final StructuredOutputInvoker structuredOutputInvoker;

    // The middle DTO is used to receive AI's response.
    private record ResumeAnalysisResponseDTO(
        int overallScore,
        ScoreDetailDTO scoreDetail,
        String summary,
        @JsonSetter(contentNulls = Nulls.FAIL) List<String> strengths,
        @JsonSetter(contentNulls = Nulls.FAIL) List<SuggestionDTO> suggestions
    ) {
        ResumeAnalysisResponseDTO {
            if (scoreDetail == null || overallScore != scoreDetail.total()) {
                throw new IllegalArgumentException("The overall score must equal the sum of the five scores.");
            }
        }
    }

    private record ScoreDetailDTO(
        int contentScore,
        int structureScore,
        int skillMatchScore,
        int expressionScore,
        int projectScore
    ) {
        ScoreDetailDTO {
            requireScoreInRange(contentScore, 15, "contentScore");
            requireScoreInRange(structureScore, 15, "structureScore");
            requireScoreInRange(skillMatchScore, 20, "skillMatchScore");
            requireScoreInRange(expressionScore, 10, "expressionScore");
            requireScoreInRange(projectScore, 40, "projectScore");
        }

        private static void requireScoreInRange(int score, int maximum, String field) {
            if (score < 0 || score > maximum) {
                throw new IllegalArgumentException(field + " must be between 0 and " + maximum + ".");
            }
        }

        private int total() {
            return contentScore + structureScore + skillMatchScore + expressionScore + projectScore;
        }
    }

    private record SuggestionDTO(
        String category,
        String priority,
        String issue,
        String recommendation
    ) {
        SuggestionDTO {
            if (category.isBlank() || issue.isBlank() || recommendation.isBlank()) {
                throw new IllegalArgumentException("Suggestion fields must contain text.");
            }
            if (!SUGGESTION_PRIORITIES.contains(priority)) {
                throw new IllegalArgumentException("Suggestion priority must be High, Medium, or Low.");
            }
        }
    }

    public ResumeGradingService(
            LlmProviderRegistry llmProviderRegistry,
            StructuredOutputInvoker structuredOutputInvoker,
            ResumeAnalysisProperties properties,
            ResourceLoader resourceLoader) throws IOException {
        this.llmProviderRegistry = llmProviderRegistry;
        this.structuredOutputInvoker = structuredOutputInvoker;
        this.systemPromptTemplate = new PromptTemplate(
            resourceLoader.getResource(properties.getSystemPromptPath())
                .getContentAsString(StandardCharsets.UTF_8)
        );
        this.userPromptTemplate = new PromptTemplate(
            resourceLoader.getResource(properties.getUserPromptPath())
                .getContentAsString(StandardCharsets.UTF_8)
        );
        // Apply strict decoding only to incoming resume reports, including when schema validation is disabled.
        var gradingMapper = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES,
                DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES,
                DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES,
                DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .withCoercionConfig(LogicalType.Textual, coercion -> coercion
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .build();
        this.outputConverter = new BeanOutputConverter<>(ResumeAnalysisResponseDTO.class, gradingMapper);
    }

    /**
     * Scores extracted resume text. A {@link BusinessException} lets the worker retry invalid
     * or failed model responses before recording a failed task.
     */
    public ResumeAnalysisResponse analyzeResume(String resumeText) {
        log.info("Starting analysis of curriculum vitae, text length: {} Character", resumeText.length());

        // Load System Hint
        String systemPrompt = systemPromptTemplate.render();

        // Load user-ink words and fill variables
        Map<String, Object> variables = new HashMap<>();
        variables.put("resumeText", resumeText);
        String userPrompt = userPromptTemplate.render(variables);

        // Add formatting instructions to system tip words
        String systemPromptWithFormat = systemPrompt + "\n\n" + outputConverter.getFormat();

        // Call AI:Structured OutputInvolker has been retested with configuration and will be thrown out after the retest has run out
        // BusinessExceptation of RESUME_ANALYSIS_FAILED, which no longer covers a meaningless layer of catch
        ChatClient chatClient = llmProviderRegistry.getDefaultChatClient();
        ResumeAnalysisResponseDTO dto = structuredOutputInvoker.invoke(
            chatClient,
            systemPromptWithFormat,
            userPrompt,
            outputConverter,
            ErrorCode.RESUME_ANALYSIS_FAILED,
            "CV analysis failed:",
            "Resume Analysis",
            log
        );
        log.debug("AI response successful: overallScore={}", dto.overallScore());

        // Convert to Object
        ResumeAnalysisResponse result = convertToResponse(dto, resumeText);
        log.info("The curriculum vitae analysis was completed, with total score: {}", result.overallScore());

        return result;
    }

    /**
     * Convert DTO to target
     */
    private ResumeAnalysisResponse convertToResponse(ResumeAnalysisResponseDTO dto, String originalText) {
        ScoreDetail scoreDetail = new ScoreDetail(
            dto.scoreDetail().contentScore(),
            dto.scoreDetail().structureScore(),
            dto.scoreDetail().skillMatchScore(),
            dto.scoreDetail().expressionScore(),
            dto.scoreDetail().projectScore()
        );

        List<Suggestion> suggestions = dto.suggestions().stream()
            .map(s -> new Suggestion(s.category(), s.priority(), s.issue(), s.recommendation()))
            .toList();

        return new ResumeAnalysisResponse(
            dto.overallScore(),
            scoreDetail,
            dto.summary(),
            dto.strengths(),
            suggestions,
            originalText
        );
    }
}
