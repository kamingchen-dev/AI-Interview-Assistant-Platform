package interview.guide.modules.resume.service;

import interview.guide.common.ai.LlmProviderRegistry;
import interview.guide.common.constant.AsyncTaskStreamConstants;
import interview.guide.common.constant.CommonConstants;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.infrastructure.file.FileStorageService;
import interview.guide.infrastructure.redis.RedisService;
import interview.guide.modules.interview.model.ResumeAnalysisResponse;
import interview.guide.modules.interview.model.ResumeAnalysisResponse.ScoreDetail;
import interview.guide.modules.resume.listener.ResumeAnalysisRecoveryScheduler;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Object;
import tools.jackson.databind.JsonNode;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("简历上传与分析集成回归")
@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext
@Execution(ExecutionMode.SAME_THREAD)
@ActiveProfiles("resume-regression")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "server.address=127.0.0.1",
    "app.ai.default-provider=dashscope",
    "app.ai.providers.dashscope.base-url=http://127.0.0.1:1/v1",
    "app.ai.providers.dashscope.api-key=resume-regression-only",
    "app.ai.security.api-key-encryption-key=resume-regression-only",
    "app.ai.config-yaml-path=",
    "app.ai.config-env-path=",
    "app.ai.structured-max-attempts=2",
    "app.ai.structured-schema-validation-enabled=true",
    "app.storage.region=us-east-1",
    "app.storage.auto-create-bucket=true"
})
class ResumeUploadServiceIntegrationTest {

  private static final String BUCKET = "resume-regression";
  private static final String DATABASE = "resume_regression";
  private static final String TEST_PASSWORD = "resume-regression";
  private static final String STORAGE_ACCESS_KEY = "resume-regression";
  private static final String STORAGE_SECRET_KEY = UUID.randomUUID().toString();
  private static final int REQUESTS = 4;
  private static final int WAIT_SECONDS = 25;
  private static final String VALID_REPORT = """
      {"overallScore":85,"scoreDetail":{"contentScore":13,"structureScore":12,"skillMatchScore":17,
      "expressionScore":9,"projectScore":34},"summary":"Synthetic report","strengths":[],"suggestions":[]}
      """;

  @Container
  private static final GenericContainer<?> POSTGRES = new GenericContainer<>("pgvector/pgvector:pg16")
      .withEnv("POSTGRES_DB", DATABASE)
      .withEnv("POSTGRES_PASSWORD", TEST_PASSWORD)
      .withExposedPorts(5432)
      .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*", 2));

  @Container
  private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
      .withExposedPorts(6379);

  @Container
  private static final GenericContainer<?> RUSTFS = new GenericContainer<>("rustfs/rustfs:1.1.0")
      .withEnv("RUSTFS_ACCESS_KEY", STORAGE_ACCESS_KEY)
      .withEnv("RUSTFS_SECRET_KEY", STORAGE_SECRET_KEY)
      .withEnv("RUSTFS_RPC_SECRET", UUID.randomUUID().toString())
      .withEnv("RUSTFS_CONSOLE_ENABLE", "false")
      .withCommand("/data")
      .withExposedPorts(9000)
      .waitingFor(Wait.forHttp("/health/ready").forPort(9000));

  @DynamicPropertySource
  static void configureContainers(DynamicPropertyRegistry properties) {
    properties.add("spring.datasource.url", () -> "jdbc:postgresql://%s:%d/%s"
        .formatted(POSTGRES.getHost(), POSTGRES.getMappedPort(5432), DATABASE));
    properties.add("spring.datasource.username", () -> "postgres");
    properties.add("spring.datasource.password", () -> TEST_PASSWORD);
    properties.add("spring.redis.redisson.config", () -> """
        singleServerConfig:
          address: "redis://%s:%d"
        """.formatted(REDIS.getHost(), REDIS.getMappedPort(6379)));
    properties.add("app.storage.endpoint", () -> "http://%s:%d"
        .formatted(RUSTFS.getHost(), RUSTFS.getMappedPort(9000)));
    properties.add("app.storage.access-key", () -> STORAGE_ACCESS_KEY);
    properties.add("app.storage.secret-key", () -> STORAGE_SECRET_KEY);
    properties.add("app.storage.bucket", () -> BUCKET);
  }

  @LocalServerPort
  private int port;

  @Autowired
  private JdbcTemplate jdbc;

  @Autowired
  private S3Client s3;

  @Autowired
  private RedisService redis;

  @Autowired
  private ResumePersistenceService persistence;

  @Autowired
  private ResumeUploadService uploadService;

  @Autowired
  private ResumeAnalysisRecoveryScheduler recoveryScheduler;

  @Autowired
  private ResumeDeleteService deleteService;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @MockitoSpyBean
  private FileStorageService storage;

  @MockitoSpyBean
  private LlmProviderRegistry providers;

  private final ChatModel model = mock(ChatModel.class);
  private RestClient http;

  @BeforeEach
  void setUp() {
    var requests = new SimpleClientHttpRequestFactory();
    requests.setConnectTimeout(Duration.ofSeconds(5));
    requests.setReadTimeout(Duration.ofSeconds(WAIT_SECONDS + 10));
    http = RestClient.builder().baseUrl("http://127.0.0.1:" + port)
        .requestFactory(requests).build();

    when(model.getOptions()).thenReturn(ChatOptions.builder().build());
    when(model.call(any(Prompt.class))).thenReturn(chatResponse(VALID_REPORT));
    doReturn(ChatClient.builder(model).build()).when(providers).getDefaultChatClient();
  }

  @Test
  @DisplayName("四路同内容并发上传只保留一条简历、一份报告和一个 S3 对象")
  void deduplicatesFourConcurrentIdenticalUploads() throws Exception {
    String filename = "concurrent-" + UUID.randomUUID() + ".txt";
    byte[] payload = ("Fictional Java resume for " + filename).getBytes(StandardCharsets.UTF_8);
    var initialKeys = resumeKeys();
    long initialMessages = redis.streamLen(AsyncTaskStreamConstants.RESUME_ANALYZE_STREAM_KEY);
    var allObjectsWritten = new CyclicBarrier(REQUESTS);
    var uploadedKeys = new ConcurrentLinkedQueue<String>();
    doAnswer(invocation -> {
      String key = (String) invocation.callRealMethod();
      uploadedKeys.add(key);
      // Each request has seen no matching row and written its object before any insert can start.
      allObjectsWritten.await(WAIT_SECONDS, SECONDS);
      return key;
    }).when(storage).uploadResume(any());

    var start = new CyclicBarrier(REQUESTS);
    var workers = new ThreadPoolExecutor(REQUESTS, REQUESTS, 0, SECONDS,
        new ArrayBlockingQueue<>(REQUESTS));
    var responses = new ArrayList<UploadReceipt>();
    try {
      var requests = new ArrayList<Future<UploadReceipt>>();
      for (int i = 0; i < REQUESTS; i++) {
        requests.add(workers.submit(() -> {
          start.await(WAIT_SECONDS, SECONDS);
          return upload(filename, payload);
        }));
      }
      for (Future<UploadReceipt> request : requests) {
        responses.add(request.get(WAIT_SECONDS + 15, SECONDS));
      }
    } finally {
      workers.shutdownNow();
    }

    assertThat(responses).filteredOn(receipt -> !receipt.duplicate()).hasSize(1);
    assertThat(responses).filteredOn(UploadReceipt::duplicate)
        .hasSize(REQUESTS - 1).extracting(UploadReceipt::enqueueAccepted).containsOnly(false);
    UploadReceipt winner = responses.stream().filter(receipt -> !receipt.duplicate())
        .findFirst().orElseThrow();
    assertThat(winner.enqueueAccepted()).isTrue();
    assertThat(responses).extracting(UploadReceipt::resumeId).containsOnly(winner.resumeId());
    assertThat(responses).extracting(UploadReceipt::fileKey).containsOnly(winner.fileKey());

    assertThat(uploadedKeys).hasSize(REQUESTS).doesNotHaveDuplicates().contains(winner.fileKey());
    var deleted = ArgumentCaptor.forClass(String.class);
    verify(storage, times(REQUESTS - 1)).deleteResume(deleted.capture());
    assertThat(deleted.getAllValues()).containsExactlyInAnyOrderElementsOf(
        uploadedKeys.stream().filter(key -> !key.equals(winner.fileKey())).toList());
    assertThat(resumeKeys()).containsAll(initialKeys).contains(winner.fileKey())
        .hasSize(initialKeys.size() + 1);
    byte[] stored = s3.getObjectAsBytes(request -> request.bucket(BUCKET).key(winner.fileKey()))
        .asByteArray();
    String hash = sha256(payload);
    assertThat(stored).isEqualTo(payload);
    assertThat(sha256(stored)).isEqualTo(hash);

    assertThat(jdbc.queryForObject("SELECT count(*) FROM resumes WHERE original_filename = ?",
        Long.class, filename)).isOne();
    assertThat(jdbc.queryForMap("""
        SELECT file_hash, storage_key, access_count FROM resumes WHERE id = ?
        """, winner.resumeId()))
        .containsEntry("file_hash", hash)
        .containsEntry("storage_key", winner.fileKey())
        .containsEntry("access_count", REQUESTS);
    awaitStatus(winner.resumeId(), "COMPLETED");
    assertThat(reports(winner.resumeId())).extracting(report -> report.get("overall_score"))
        .containsExactly(85);
    assertThat(redis.streamLen(AsyncTaskStreamConstants.RESUME_ANALYZE_STREAM_KEY))
        .isEqualTo(initialMessages + 1);
    verify(model).call(any(Prompt.class));
  }

  @Test
  @DisplayName("重新分析回填历史正文，拒绝过期任务写入和越界评分，保留历史报告")
  void preservesHistoryWhenReanalysisRejectsInvalidScores() throws Exception {
    String filename = "reanalysis-" + UUID.randomUUID() + ".txt";
    String originalText = "Fictional Java resume for " + filename;
    long resumeId = upload(filename, originalText.getBytes(StandardCharsets.UTF_8)).resumeId();
    awaitStatus(resumeId, "COMPLETED");
    var originalReports = reports(resumeId);
    assertThat(originalReports).extracting(report -> report.get("overall_score"))
        .containsExactly(85);
    long initialMessages = redis.streamLen(AsyncTaskStreamConstants.RESUME_ANALYZE_STREAM_KEY);
    assertThat(jdbc.update("UPDATE resumes SET resume_text = NULL WHERE id = ?", resumeId)).isOne();

    var modelInvoked = new CountDownLatch(1);
    var allowReply = new CountDownLatch(1);
    String invalidReport = VALID_REPORT.replace("\"overallScore\":85", "\"overallScore\":90")
        .replace("\"contentScore\":13", "\"contentScore\":18");
    doAnswer(invocation -> {
      modelInvoked.countDown();
      assertThat(allowReply.await(WAIT_SECONDS, SECONDS)).isTrue();
      return chatResponse(invalidReport);
    }).when(model).call(any(Prompt.class));

    try {
      successful(http.post().uri("/api/resumes/{id}/reanalyze", resumeId)
          .retrieve().body(JsonNode.class));
      assertThat(modelInvoked.await(WAIT_SECONDS, SECONDS)).isTrue();
      assertThat(jdbc.queryForMap("""
          SELECT analyze_status, resume_text, access_count FROM resumes WHERE id = ?
          """, resumeId))
          .containsEntry("analyze_status", "PROCESSING")
          .containsEntry("resume_text", originalText)
          .containsEntry("access_count", 1);

      assertThatThrownBy(() -> persistence.restoreTextIfAnalysisOwned(
          resumeId, "stale-attempt", "Outdated text"))
          .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getCode())
              .isEqualTo(ErrorCode.RESUME_ANALYSIS_FAILED.getCode()));
      var staleReport = new ResumeAnalysisResponse(85, new ScoreDetail(13, 12, 17, 9, 34),
          "Outdated report", List.of(), List.of(), originalText);
      assertThatThrownBy(() -> persistence.saveAnalysisIfOwned(resumeId, "stale-attempt", staleReport))
          .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getCode())
              .isEqualTo(ErrorCode.RESUME_ANALYSIS_FAILED.getCode()));
    } finally {
      allowReply.countDown();
    }

    awaitStatus(resumeId, "FAILED");
    assertThat(jdbc.queryForMap("SELECT resume_text, access_count FROM resumes WHERE id = ?", resumeId))
        .containsEntry("resume_text", originalText).containsEntry("access_count", 1);
    assertThat(reports(resumeId)).isEqualTo(originalReports);
    assertThat(persistence.getLatestAnalysisAsDTO(resumeId)).hasValueSatisfying(report -> {
      assertThat(report.overallScore()).isEqualTo(85);
      assertThat(report.originalText()).isEqualTo(originalText);
    });
    assertThat(redis.streamLen(AsyncTaskStreamConstants.RESUME_ANALYZE_STREAM_KEY))
        .isEqualTo(initialMessages + 1 + AsyncTaskStreamConstants.MAX_RETRY_COUNT);
    verify(model, times(1 + 2 * (1 + AsyncTaskStreamConstants.MAX_RETRY_COUNT)))
        .call(any(Prompt.class));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PENDING", "PROCESSING"})
  @DisplayName("过期的待处理或处理中任务可恢复，旧尝试不得写回")
  void recoversStaleAnalysis(String state) throws Exception {
    String filename = "recovery-" + UUID.randomUUID() + ".txt";
    long resumeId = jdbc.queryForObject("""
        INSERT INTO resumes (file_hash, original_filename, uploaded_at, resume_text, analyze_status,
            analyze_attempt_id, analyze_updated_at)
        VALUES (?, ?, now(), ?, ?, ?, now() - INTERVAL '1 hour') RETURNING id
        """, Long.class, sha256(filename.getBytes(StandardCharsets.UTF_8)), filename,
        "Fictional Java resume", state, "PROCESSING".equals(state) ? "obsolete-attempt" : null);
    long initialMessages = redis.streamLen(AsyncTaskStreamConstants.RESUME_ANALYZE_STREAM_KEY);

    recoveryScheduler.recoverStuckTasks();

    awaitStatus(resumeId, "COMPLETED");
    assertThat(redis.streamLen(AsyncTaskStreamConstants.RESUME_ANALYZE_STREAM_KEY))
        .isEqualTo(initialMessages + 1);
    assertThat(jdbc.queryForObject("SELECT analyze_recovery_count FROM resumes WHERE id = ?",
        Integer.class, resumeId)).isOne();
    assertThat(reports(resumeId)).extracting(report -> report.get("overall_score")).containsExactly(85);
    var obsolete = new ResumeAnalysisResponse(85, new ScoreDetail(13, 12, 17, 9, 34),
        "Old report", List.of(), List.of(), "Outdated text");
    assertThatThrownBy(() -> persistence.saveAnalysisIfOwned(resumeId, "obsolete-attempt", obsolete))
        .isInstanceOf(BusinessException.class);
    assertThat(reports(resumeId)).hasSize(1);
  }

  @Test
  @DisplayName("分析报告与完成状态一起提交，回滚后原尝试仍可重试")
  void commitsReportAndCompletionTogether() throws Exception {
    String filename = "atomic-" + UUID.randomUUID() + ".txt";
    String attempt = UUID.randomUUID().toString();
    long resumeId = jdbc.queryForObject("""
        INSERT INTO resumes (file_hash, original_filename, uploaded_at, analyze_status,
            analyze_attempt_id, analyze_updated_at)
        VALUES (?, ?, now(), 'PROCESSING', ?, now()) RETURNING id
        """, Long.class, sha256(filename.getBytes(StandardCharsets.UTF_8)), filename, attempt);
    var report = new ResumeAnalysisResponse(85, new ScoreDetail(13, 12, 17, 9, 34),
        "Atomic report", List.of(), List.of(), "Synthetic resume");

    new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
      persistence.saveAnalysisIfOwned(resumeId, attempt, report);
      assertThat(persistence.findById(resumeId).orElseThrow().getAnalyzeStatus().name())
          .isEqualTo("COMPLETED");
      transaction.setRollbackOnly();
    });
    assertThat(reports(resumeId)).isEmpty();
    assertThat(jdbc.queryForMap("SELECT analyze_status, analyze_attempt_id FROM resumes WHERE id = ?", resumeId))
        .containsEntry("analyze_status", "PROCESSING")
        .containsEntry("analyze_attempt_id", attempt);

    persistence.saveAnalysisIfOwned(resumeId, attempt, report);
    assertThat(jdbc.queryForMap("SELECT analyze_status, analyze_attempt_id FROM resumes WHERE id = ?", resumeId))
        .containsEntry("analyze_status", "COMPLETED")
        .containsEntry("analyze_attempt_id", null);
    assertThatThrownBy(() -> persistence.saveAnalysisIfOwned(resumeId, attempt, report))
        .isInstanceOf(BusinessException.class);
    assertThat(reports(resumeId)).hasSize(1);
  }

  @Test
  @DisplayName("关联记录回滚后保留，提交删除后才清理 RustFS 对象")
  void removesTheOriginalOnlyAfterDatabaseDeletion() {
    String filename = "delete-" + UUID.randomUUID() + ".txt";
    var file = new MockMultipartFile("file", filename, "text/plain",
        ("Fictional resume " + filename).getBytes(StandardCharsets.UTF_8));
    var stored = (Map<?, ?>) uploadService.uploadAndAnalyze(file).get("storage");
    long resumeId = (long) stored.get("resumeId");
    String fileKey = (String) stored.get("fileKey");
    awaitStatus(resumeId, "COMPLETED");
    jdbc.update("""
        INSERT INTO interview_sessions (session_id, created_at, resume_id) VALUES (?, now(), ?)
        """, UUID.randomUUID().toString(), resumeId);

    new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
      persistence.deleteResume(resumeId);
      transaction.setRollbackOnly();
    });
    assertThat(reports(resumeId)).hasSize(1);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM interview_sessions WHERE resume_id = ?",
        Long.class, resumeId)).isOne();
    assertThat(resumeKeys()).contains(fileKey);

    doAnswer(invocation -> {
      assertThat(jdbc.queryForObject("SELECT count(*) FROM resumes WHERE id = ?",
          Long.class, resumeId)).isZero();
      assertThat(jdbc.queryForObject("SELECT count(*) FROM interview_sessions WHERE resume_id = ?",
          Long.class, resumeId)).isZero();
      assertThat(reports(resumeId)).isEmpty();
      return invocation.callRealMethod();
    }).when(storage).deleteResume(fileKey);

    deleteService.deleteResume(resumeId);
    assertThat(resumeKeys()).doesNotContain(fileKey);
  }

  private UploadReceipt upload(String filename, byte[] payload) {
    var multipart = new MultipartBodyBuilder();
    multipart.part("file", payload, MediaType.TEXT_PLAIN).filename(filename);
    var data = successful(http.post().uri("/api/resumes/upload")
        .contentType(MediaType.MULTIPART_FORM_DATA).body(multipart.build())
        .retrieve().body(JsonNode.class));
    assertThat(data.path("enqueueAccepted").isBoolean()).isTrue();
    return new UploadReceipt(data.path("storage").path("resumeId").longValue(),
        data.path("storage").path("fileKey").asString(), data.path("duplicate").booleanValue(),
        data.path("enqueueAccepted").booleanValue());
  }

  private static JsonNode successful(JsonNode response) {
    assertThat(response).isNotNull();
    assertThat(response.path("code").intValue()).as(response.toString())
        .isEqualTo(CommonConstants.StatusCode.SUCCESS);
    return response.path("data");
  }

  private void awaitStatus(long resumeId, String status) {
    await().atMost(Duration.ofSeconds(WAIT_SECONDS)).untilAsserted(() ->
        assertThat(jdbc.queryForObject("SELECT analyze_status FROM resumes WHERE id = ?",
            String.class, resumeId)).isEqualTo(status));
  }

  private List<Map<String, Object>> reports(long resumeId) {
    return jdbc.queryForList("SELECT * FROM resume_analyses WHERE resume_id = ? ORDER BY id", resumeId);
  }

  private List<String> resumeKeys() {
    return s3.listObjectsV2Paginator(request -> request.bucket(BUCKET).prefix("resumes/"))
        .contents().stream().map(S3Object::key).toList();
  }

  private static String sha256(byte[] payload) throws Exception {
    return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload));
  }

  private static ChatResponse chatResponse(String json) {
    return new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
  }

  private record UploadReceipt(long resumeId, String fileKey, boolean duplicate, boolean enqueueAccepted) {}
}
