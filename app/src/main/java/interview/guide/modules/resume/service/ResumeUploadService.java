package interview.guide.modules.resume.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.model.AsyncTaskStatus;
import interview.guide.common.transaction.TransactionalExecutor;
import interview.guide.infrastructure.file.FileValidationService;
import interview.guide.infrastructure.file.FileHashService;
import interview.guide.modules.resume.listener.AnalyzeStreamProducer;
import interview.guide.modules.resume.model.ResumeAnalysisResponse;
import interview.guide.modules.resume.model.ResumeEntity;
import interview.guide.modules.resume.repository.ResumeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;


@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeUploadService {

    private final ResumeParseService parseService;
    private final ResumePersistenceService persistenceService;
    private final ResumeProperties resumeProperties;
    private final FileValidationService fileValidationService;
    private final FileHashService fileHashService;
    private final AnalyzeStreamProducer analyzeStreamProducer;
    private final ResumeRepository resumeRepository;
    private final TransactionalExecutor transactionalExecutor;


    public Map<String, Object> uploadAndAnalyze(org.springframework.web.multipart.MultipartFile file) {
        long startTime = System.currentTimeMillis();

        fileValidationService.validateFile(file, resumeProperties.getMaxFileSizeBytes(), "简历");

        String fileName = file.getOriginalFilename();
        long fileSize = file.getSize();
        log.info("收到简历上传请求: {}, 大小: {} bytes ({}), 上传开始处理",
            fileName, fileSize, formatFileSize(fileSize));

        String contentType = parseService.detectContentType(file);
        validateContentType(contentType);

        String fileHash = fileHashService.calculateHash(file);
        Optional<ResumeEntity> existingResume = persistenceService.findExistingResume(fileHash);
        if (existingResume.isPresent()) {
            log.info("简历上传处理完成（重复）: {} - 耗时: {}ms",
                fileName, System.currentTimeMillis() - startTime);
            return handleDuplicateResume(existingResume.get());
        }

        long parseStart = System.currentTimeMillis();
        String resumeText = parseService.parseResume(file);
        if (resumeText == null || resumeText.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.RESUME_PARSE_FAILED, "无法从文件中提取文本内容，请确保文件不是扫描版PDF");
        }
        log.info("简历文本解析完成: {} - 解析耗时: {}ms, 文本长度: {} 字符",
            fileName, System.currentTimeMillis() - parseStart, resumeText.length());

        ResumeEntity savedResume = persistenceService.saveResume(file, resumeText, fileHash);

        boolean taskQueued = analyzeStreamProducer.sendAnalyzeTask(savedResume.getId());

        long totalTime = System.currentTimeMillis() - startTime;
        log.info("简历上传处理完成: {}, resumeId={} - 总耗时: {}ms (解析+存储+入库)",
            fileName, savedResume.getId(), totalTime);

        return Map.of(
            "resume", Map.of(
                "id", savedResume.getId(),
                "filename", savedResume.getOriginalFilename(),
                "analyzeStatus", taskQueued
                    ? AsyncTaskStatus.PENDING.name()
                    : AsyncTaskStatus.FAILED.name()
            ),
            "duplicate", false
        );
    }


    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + "B";
        if (bytes < 1024 * 1024) return String.format("%.1fKB", bytes / 1024.0);
        return String.format("%.1fMB", bytes / (1024.0 * 1024.0));
    }


    private void validateContentType(String contentType) {
        fileValidationService.validateContentTypeByList(
            contentType,
            resumeProperties.getAllowedTypes(),
            "不支持的文件类型: " + contentType
        );
    }


    private Map<String, Object> handleDuplicateResume(ResumeEntity resume) {
        log.info("检测到重复简历，返回历史分析结果: resumeId={}", resume.getId());

        Optional<ResumeAnalysisResponse> analysisOpt = persistenceService.getLatestAnalysisAsDTO(resume.getId());

        return analysisOpt.map(resumeAnalysisResponse -> Map.of(
                "analysis", resumeAnalysisResponse,
                "duplicate", true
        )).orElseGet(() -> Map.of(
                "resume", Map.of(
                        "id", resume.getId(),
                        "filename", resume.getOriginalFilename(),
                        "analyzeStatus", resume.getAnalyzeStatus() != null ? resume.getAnalyzeStatus().name() : AsyncTaskStatus.PENDING.name()
                ),
                "duplicate", true
        ));
    }


    public void reanalyze(Long resumeId) {
        ResumeReanalyzeSource source = loadReanalyzeSource(resumeId);

        log.info("开始重新分析简历: resumeId={}, filename={}", resumeId, source.originalFilename());

        String resumeText = source.resumeText();
        if (!hasText(resumeText)) {
            throw new BusinessException(ErrorCode.RESUME_PARSE_FAILED, "Resume text is unavailable");
        }

        transactionalExecutor.run(
            () -> updateResumeForReanalysis(resumeId));

        boolean taskQueued = analyzeStreamProducer.sendAnalyzeTask(resumeId);
        log.info("Resume reanalysis enqueue result: resumeId={}, queued={}", resumeId, taskQueued);
    }

    private ResumeReanalyzeSource loadReanalyzeSource(Long resumeId) {
        ResumeEntity resume = resumeRepository.findById(resumeId)
            .orElseThrow(() -> new BusinessException(ErrorCode.RESUME_NOT_FOUND, "简历不存在"));
        return new ResumeReanalyzeSource(
            resume.getOriginalFilename(),
            resume.getResumeText()
        );
    }

    private void updateResumeForReanalysis(Long resumeId) {
        ResumeEntity resume = resumeRepository.findById(resumeId)
            .orElseThrow(() -> new BusinessException(ErrorCode.RESUME_NOT_FOUND, "简历不存在"));

        resume.updateAnalysisStatus(AsyncTaskStatus.PENDING, null);
        resumeRepository.save(resume);
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private record ResumeReanalyzeSource(
        String originalFilename,
        String resumeText
    ) {
    }
}
