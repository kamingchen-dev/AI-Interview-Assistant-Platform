package interview.guide.modules.resume.service;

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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Curricula vitae rating service
 * Rating and recommendation of curriculum vitae using Spring AI to call LLM
 */
@Service
public class ResumeGradingService {

    private static final Logger log = LoggerFactory.getLogger(ResumeGradingService.class);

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
        List<String> strengths,
        List<SuggestionDTO> suggestions
    ) {}

    private record ScoreDetailDTO(
        int contentScore,
        int structureScore,
        int skillMatchScore,
        int expressionScore,
        int projectScore
    ) {}

    private record SuggestionDTO(
        String category,
        String priority,
        String issue,
        String recommendation
    ) {}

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
        this.outputConverter = new BeanOutputConverter<>(ResumeAnalysisResponseDTO.class);
    }

    /**
     * Analysis of curriculum vitae and return of ratings and recommendations
     *
     * <p>Throw it up when you fail. {@link BusinessException}（{@code RESUME_ANALYSIS_FAILED}），
     * No downgrade to 0: place results will be given
     * {@link interview.guide.modules.resume.listener.AnalyzeStreamConsumer} Remember the task as
     * COMPLETED, Stream (Retry){@code retryMessage}(and restore movement control)
     * （{@code ResumeAnalysisRecoveryScheduler}The blogger says that the government is not going to be able to help the people,
     * The user saw a false 0-point report.
     *
     * @param resumeText Text of curriculum vitae
     * @return Results of analysis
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
