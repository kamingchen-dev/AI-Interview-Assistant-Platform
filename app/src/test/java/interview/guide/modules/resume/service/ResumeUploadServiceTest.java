package interview.guide.modules.resume.service;

import interview.guide.common.config.AppConfigProperties;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.model.AsyncTaskStatus;
import interview.guide.infrastructure.file.FileHashService;
import interview.guide.infrastructure.file.FileStorageService;
import interview.guide.infrastructure.file.FileValidationService;
import interview.guide.modules.interview.model.ResumeAnalysisResponse;
import interview.guide.modules.resume.listener.AnalyzeStreamProducer;
import interview.guide.modules.resume.model.ResumeEntity;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.TransactionSystemException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("简历上传去重")
class ResumeUploadServiceTest {
  private static final String TEXT = "Alex Morgan, Java developer";
  private static final String HASH = "sample-resume-hash";
  private static final String NEW_KEY = "resumes/new-upload.txt";
  private static final String NEW_URL = "http://storage/" + NEW_KEY;

  @Mock private ResumeParseService parseService;
  @Mock private FileStorageService storageService;
  @Mock private ResumePersistenceService persistenceService;
  @Mock private FileHashService fileHashService;
  @Mock private AnalyzeStreamProducer producer;

  private ResumeUploadService service;
  private MockMultipartFile file;

  @BeforeEach
  void setUp() {
    var config = new AppConfigProperties();
    config.setAllowedTypes(List.of("text/plain"));
    service = new ResumeUploadService(parseService, storageService, persistenceService,
        config, new FileValidationService(), fileHashService, producer);
    file = new MockMultipartFile("file", "resume.txt", "text/plain", TEXT.getBytes(StandardCharsets.UTF_8));
  }

  private void prepareUpload() {
    when(parseService.detectContentType(file)).thenReturn("text/plain");
    when(fileHashService.calculateHash(file)).thenReturn(HASH);
  }

  @ParameterizedTest
  @EnumSource(AsyncTaskStatus.class)
  @DisplayName("已有相同文件时保留分析状态，跳过解析、存储和重复投递")
  void reusesAnExistingResume(AsyncTaskStatus status) {
    prepareUpload();
    var resume = existingResume();
    resume.setAnalyzeStatus(status);
    when(persistenceService.recordDuplicateUpload(HASH)).thenReturn(Optional.of(resume));

    var result = service.uploadAndAnalyze(file);

    assertThat(result).containsEntry("duplicate", true).containsEntry("enqueueAccepted", false);
    assertThat(result.get("resume")).isEqualTo(Map.of(
        "id", 11L, "filename", "original.txt", "analyzeStatus", status.name()));
    verify(parseService, never()).parseResume(file);
    verifyNoInteractions(storageService, producer);
  }

  @Test
  @DisplayName("重复上传同时返回当前失败状态与可查看的历史报告")
  void returnsCurrentStatusAlongsideThePreviousReport() {
    prepareUpload();
    var resume = existingResume();
    resume.setAnalyzeStatus(AsyncTaskStatus.FAILED);
    var report = new ResumeAnalysisResponse(85,
        new ResumeAnalysisResponse.ScoreDetail(13, 12, 17, 9, 34),
        "Previous report", List.of(), List.of(), TEXT);
    when(persistenceService.recordDuplicateUpload(HASH)).thenReturn(Optional.of(resume));
    when(persistenceService.getLatestAnalysisAsDTO(resume.getId())).thenReturn(Optional.of(report));

    var result = service.uploadAndAnalyze(file);

    assertThat(result).containsEntry("analysis", report).containsEntry("duplicate", true);
    assertThat(result.get("resume")).isEqualTo(Map.of(
        "id", 11L, "filename", "original.txt", "analyzeStatus", "FAILED"));
    verifyNoInteractions(storageService, producer);
  }

  @Test
  @DisplayName("并发插入冲突时清理本次对象并返回已提交的简历")
  void reusesTheWinnerAfterAnInsertConflict() {
    prepareUpload();
    when(persistenceService.recordDuplicateUpload(HASH))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(existingResume()));
    failInsert();

    var result = service.uploadAndAnalyze(file);

    assertThat(result).containsEntry("duplicate", true).containsEntry("enqueueAccepted", false);
    assertThat(result.get("storage")).isEqualTo(Map.of(
        "fileKey", "resumes/original.txt", "fileUrl", "http://storage/resumes/original.txt",
        "resumeId", 11L));
    var calls = inOrder(persistenceService, storageService);
    calls.verify(persistenceService).saveResume(file, HASH, TEXT, NEW_KEY, NEW_URL);
    calls.verify(storageService).deleteResume(NEW_KEY);
    calls.verify(persistenceService).recordDuplicateUpload(HASH);
    verifyNoInteractions(producer);
  }

  @Test
  @DisplayName("没有对应简历的完整性错误仍以业务异常返回")
  void reportsAnInsertErrorWithoutAMatchingResume() {
    prepareUpload();
    when(persistenceService.recordDuplicateUpload(HASH)).thenReturn(Optional.empty());
    failInsert();

    assertThatThrownBy(() -> service.uploadAndAnalyze(file)).isInstanceOfSatisfying(
        BusinessException.class, error -> assertThat(error.getCode())
            .isEqualTo(ErrorCode.RESUME_UPLOAD_FAILED.getCode()));
    verify(storageService).deleteResume(NEW_KEY);
    verifyNoInteractions(producer);
  }

  @Test
  @DisplayName("数据库提交结果未知时保留可能已经被引用的原文件")
  void retainsTheObjectWhenTheCommitOutcomeIsUnknown() {
    prepareUpload();
    when(persistenceService.recordDuplicateUpload(HASH)).thenReturn(Optional.empty());
    prepareStoredUpload();
    var failure = new TransactionSystemException("Test lost commit acknowledgement");
    when(persistenceService.saveResume(file, HASH, TEXT, NEW_KEY, NEW_URL)).thenThrow(failure);

    assertThatThrownBy(() -> service.uploadAndAnalyze(file)).isSameAs(failure);
    verify(storageService, never()).deleteResume(NEW_KEY);
    verifyNoInteractions(producer);
  }

  @ParameterizedTest
  @ValueSource(booleans = { true, false })
  @DisplayName("新上传在保存后投递，返回真实投递结果并始终保留文件")
  void reportsTheEnqueueOutcomeForANewResume(boolean accepted) {
    prepareUpload();
    prepareStoredUpload();
    when(persistenceService.recordDuplicateUpload(HASH)).thenReturn(Optional.empty());
    var saved = existingResume();
    saved.setAnalyzeStatus(AsyncTaskStatus.PENDING);
    when(persistenceService.saveResume(file, HASH, TEXT, NEW_KEY, NEW_URL)).thenReturn(saved);
    when(producer.sendAnalyzeTask(saved.getId())).thenReturn(accepted);

    var result = service.uploadAndAnalyze(file);

    assertThat(result).containsEntry("duplicate", false).containsEntry("enqueueAccepted", accepted);
    assertThat((Map<?, ?>) result.get("resume")).isEqualTo(Map.of(
        "id", 11L, "filename", "original.txt", "analyzeStatus", accepted ? "PENDING" : "FAILED"));
    var calls = inOrder(persistenceService, producer);
    calls.verify(persistenceService).saveResume(file, HASH, TEXT, NEW_KEY, NEW_URL);
    calls.verify(producer).sendAnalyzeTask(saved.getId());
    verify(storageService, never()).deleteResume(NEW_KEY);
  }

  @Test
  @DisplayName("手动重试提交任务状态后才投递分析")
  void publishesAfterResettingAnalysis() {
    when(producer.sendAnalyzeTask(11L)).thenReturn(true);
    var calls = inOrder(persistenceService, producer);

    service.reanalyze(11L);

    calls.verify(persistenceService).resetAnalysisForRetry(11L);
    calls.verify(producer).sendAnalyzeTask(11L);
  }

  private void failInsert() {
    prepareStoredUpload();
    when(persistenceService.saveResume(file, HASH, TEXT, NEW_KEY, NEW_URL))
        .thenThrow(new DataIntegrityViolationException("test insert constraint violation"));
  }

  private void prepareStoredUpload() {
    when(parseService.parseResume(file)).thenReturn(TEXT);
    when(storageService.uploadResume(file)).thenReturn(NEW_KEY);
    when(storageService.getFileUrl(NEW_KEY)).thenReturn(NEW_URL);
  }

  private ResumeEntity existingResume() {
    var resume = new ResumeEntity();
    resume.setId(11L);
    resume.setOriginalFilename("original.txt");
    resume.setStorageKey("resumes/original.txt");
    resume.setStorageUrl("http://storage/resumes/original.txt");
    resume.setAnalyzeStatus(AsyncTaskStatus.PROCESSING);
    return resume;
  }
}
