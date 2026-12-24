package interview.guide.modules.resume.service;

import interview.guide.common.ai.LlmProviderRegistry;
import interview.guide.common.ai.StructuredOutputInvoker;
import interview.guide.common.ai.StructuredOutputProperties;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 回归测试：简历分析失败时必须向上抛出异常。
 *
 * <p>修复前 {@code analyzeResume} 在失败时返回 0 分占位结果，消费者据此把任务记为
 * COMPLETED，导致 Stream 重试与恢复调度双双失效。这里锁定"失败必须抛出"这一契约，
 * 防止再次退化成静默降级。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("简历评分服务测试")
class ResumeGradingServiceTest {

    @Mock
    private LlmProviderRegistry llmProviderRegistry;
    @Mock
    private StructuredOutputInvoker structuredOutputInvoker;
    @Mock
    private ResourceLoader resourceLoader;
    @Mock
    private Resource resource;

    private ResumeGradingService service;

    @BeforeEach
    void setUp() throws Exception {
        when(resourceLoader.getResource(anyString())).thenReturn(resource);
        when(resource.getContentAsString(StandardCharsets.UTF_8)).thenReturn("测试提示词");
        service = new ResumeGradingService(
            llmProviderRegistry, structuredOutputInvoker, new ResumeAnalysisProperties(), resourceLoader);
    }

    @Test
    @DisplayName("LLM 调用失败时抛出业务异常，而不是返回 0 分占位结果")
    void shouldPropagateGradingFailureInsteadOfReturningDegradedResult() {
        when(structuredOutputInvoker.invoke(any(), anyString(), anyString(), any(), any(),
            anyString(), anyString(), any()))
            .thenThrow(new BusinessException(ErrorCode.RESUME_ANALYSIS_FAILED, "简历分析失败"));

        assertThatThrownBy(() -> service.analyzeResume("简历正文"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("简历分析失败");
    }

    @Test
    @DisplayName("非业务异常也不再被吞成占位结果")
    void shouldPropagateUnexpectedFailure() {
        when(structuredOutputInvoker.invoke(any(), anyString(), anyString(), any(), any(),
            anyString(), anyString(), any()))
            .thenThrow(new IllegalStateException("连接被重置"));

        assertThatThrownBy(() -> service.analyzeResume("简历正文"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("连接被重置");
    }

    @Test
    @DisplayName("分项越界及总分不一致都会重试，合法评分才会返回")
    void retriesInvalidRubricScores() throws Exception {
        ChatClient client = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        when(llmProviderRegistry.getDefaultChatClient()).thenReturn(client);
        var call = client.prompt().system(anyString()).user(anyString()).call();
        when(call.content()).thenReturn(gradingResult(90, 18), gradingResult(99, 13), gradingResult(85, 13));
        var properties = new StructuredOutputProperties();
        properties.setStructuredMaxAttempts(3);
        properties.setStructuredSchemaValidationEnabled(false);
        var invoker = new StructuredOutputInvoker(properties, null);
        var grading = new ResumeGradingService(
            llmProviderRegistry, invoker, new ResumeAnalysisProperties(), resourceLoader);

        var result = grading.analyzeResume("Sample resume");

        assertThat(result.overallScore()).isEqualTo(85);
        assertThat(result.scoreDetail().contentScore()).isEqualTo(13);
        verify(call, times(3)).content();
    }

    @Test
    @DisplayName("默认 Schema 校验下重试越界分数并接受合法结果")
    void retriesInvalidScoresWithDefaultSchemaValidation() throws Exception {
      ChatModel model = mock(ChatModel.class);
      when(model.getOptions()).thenReturn(ChatOptions.builder().build());
      when(llmProviderRegistry.getDefaultChatClient()).thenReturn(ChatClient.builder(model).build());
      when(model.call(any(Prompt.class))).thenReturn(
          chatResponse(gradingResult(90, 18)), chatResponse(gradingResult(85, 13)));
      var grading = createGradingService(new StructuredOutputProperties());

      var result = grading.analyzeResume("Sample resume");

      assertThat(result.overallScore()).isEqualTo(85);
      assertThat(result.scoreDetail().contentScore()).isEqualTo(13);
      verify(model, times(2)).call(any(Prompt.class));
    }

    @ParameterizedTest
    @MethodSource("malformedScoreReports")
    @DisplayName("拒绝非法分数、无效建议和损坏的评分 JSON")
    void rejectsMalformedScoreReports(String malformedReport) throws Exception {
      ChatClient client = mock(ChatClient.class, RETURNS_DEEP_STUBS);
      when(llmProviderRegistry.getDefaultChatClient()).thenReturn(client);
      var call = client.prompt().system(anyString()).user(anyString()).call();
      when(call.content()).thenReturn(malformedReport);
      var properties = new StructuredOutputProperties();
      properties.setStructuredSchemaValidationEnabled(false);
      var grading = createGradingService(properties);

      assertThatThrownBy(() -> grading.analyzeResume("Sample resume"))
          .isInstanceOfSatisfying(BusinessException.class, error ->
              assertThat(error.getCode()).isEqualTo(ErrorCode.RESUME_ANALYSIS_FAILED.getCode()));
      verify(call, times(2)).content();
    }

    private ResumeGradingService createGradingService(StructuredOutputProperties properties) throws Exception {
      return new ResumeGradingService(llmProviderRegistry, new StructuredOutputInvoker(properties, null),
          new ResumeAnalysisProperties(), resourceLoader);
    }

    private static ChatResponse chatResponse(String content) {
      return new ChatResponse(List.of(new Generation(new AssistantMessage(content))));
    }

    private static Stream<String> malformedScoreReports() {
      String suggestion = """
          {"category": "Skills", "priority": "High", "issue": "Needs evidence",
           "recommendation": "Mention a test"}
          """;
      String valid = gradingResult(85, 13);
      return Stream.of(
          gradingResult(72, 13).replace("\"contentScore\": 13, ", ""),
          gradingResult(72, 13).replace("\"contentScore\": 13", "\"contentScore\": null"),
          gradingResult(85, 13).replace("\"contentScore\": 13", "\"contentScore\": 13.5"),
          gradingResult(85, 13).replace("\"contentScore\": 13", "\"contentScore\": \"13\""),
          gradingResult(85, 13).replace("\"contentScore\": 13", "\"contentScore\": -1, \"contentScore\": 13"),
          gradingResult(85, 13) + "{}",
          gradingResult(71, -1),
          "{\"overallScore\":",
          valid.replace("\"suggestions\": []", "\"suggestions\": [null]"),
          valid.replace("\"suggestions\": []", "\"suggestions\": {}"),
          valid.replace("\"suggestions\": []", "\"suggestions\": [" + suggestion.replace("\"High\"", "\"Urgent\"") + "]"),
          valid.replace("\"suggestions\": []", "\"suggestions\": [" + suggestion.replace("\"Skills\"", "7") + "]"),
          valid.replace("\"suggestions\": []", "\"suggestions\": [" + suggestion.replace("\"Mention a test\"", "\" \"") + "]"));
    }

    private static String gradingResult(int total, int contentScore) {
        return """
            {"overallScore": %d, "scoreDetail": {"contentScore": %d, "structureScore": 12,
             "skillMatchScore": 17, "expressionScore": 9, "projectScore": 34},
             "summary": "Sample feedback", "strengths": [], "suggestions": []}
            """.formatted(total, contentScore);
    }
}
