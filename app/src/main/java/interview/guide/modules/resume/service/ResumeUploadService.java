package interview.guide.modules.resume.service;

import interview.guide.common.config.AppConfigProperties;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.model.AsyncTaskStatus;
import interview.guide.common.transaction.TransactionalExecutor;
import interview.guide.infrastructure.file.FileStorageService;
import interview.guide.infrastructure.file.FileValidationService;
import interview.guide.modules.interview.model.ResumeAnalysisResponse;
import interview.guide.modules.resume.listener.AnalyzeStreamProducer;
import interview.guide.modules.resume.model.ResumeEntity;
import interview.guide.modules.resume.repository.ResumeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;

/**
 * Curricula vitae upload service
 * Business logic for processing curriculum vitae uploads and parsing
 * AI Analysis to aversion, achieved by Redis Stream
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeUploadService {

    private final ResumeParseService parseService;
    private final FileStorageService storageService;
    private final ResumePersistenceService persistenceService;
    private final AppConfigProperties appConfig;
    private final FileValidationService fileValidationService;
    private final AnalyzeStreamProducer analyzeStreamProducer;
    private final ResumeRepository resumeRepository;
    private final TransactionalExecutor transactionalExecutor;

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024; // 10MB

    /**
     * Upload and analyse curriculum vitae (speech)
     *
     * @param file Curricula vitae
     * @return Upload results (analysis will be conducted in a heterogeneous manner)
     */
    public Map<String, Object> uploadAndAnalyze(org.springframework.web.multipart.MultipartFile file) {
        long startTime = System.currentTimeMillis();

        // 1. Authentication file
        fileValidationService.validateFile(file, MAX_FILE_SIZE, "Resume");

        String fileName = file.getOriginalFilename();
        long fileSize = file.getSize();
        log.info("Requests received for the uploading of curricula vitae: {}, Size: {} bytes ({}, upload start processing",
            fileName, fileSize, formatFileSize(fileSize));

        // 2. Authenticate File Type
        String contentType = parseService.detectContentType(file);
        validateContentType(contentType);

        // 3. Check if curriculum vitae exist (develop)
        Optional<ResumeEntity> existingResume = persistenceService.findExistingResume(file);
        if (existingResume.isPresent()) {
            log.info("Reloading complete (repeated): {} - Time-consuming: {}ms",
                fileName, System.currentTimeMillis() - startTime);
            return handleDuplicateResume(existingResume.get());
        }

        // 4. Parsing curriculum vitae
        long parseStart = System.currentTimeMillis();
        String resumeText = parseService.parseResume(file);
        if (resumeText == null || resumeText.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.RESUME_PARSE_FAILED, "Could not extract text from this resume.");
        }
        log.info("Text of curriculum vitae parsed: {} - Parsing time: {}ms, text length: {} Character",
            fileName, System.currentTimeMillis() - parseStart, resumeText.length());

        // 5. Save curriculum vitae to RustFS
        long storageStart = System.currentTimeMillis();
        String fileKey = storageService.uploadResume(file);
        String fileUrl = storageService.getFileUrl(fileKey);
        log.info("The curriculum vitae has been stored in RustFS: {} - Storage time: {}ms",
            fileKey, System.currentTimeMillis() - storageStart);

        // 6. Saves curriculum vitae to database (state PENDING); removes orphan objects by fileKey when failed (CV is parsed and uploaded, and compensation is only after S3 has succeeded)
        ResumeEntity savedResume;
        try {
            savedResume = persistenceService.saveResume(file, resumeText, fileKey, fileUrl);
        } catch (Exception dbError) {
            try {
                storageService.deleteResume(fileKey);
                log.warn("Database failure to save compensated for removing orphan object: fileKey={}", fileKey);
            } catch (Exception cleanupError) {
                log.error("The loss of orphan objects requires manual clean-up: fileKey={}, error={}",
                    fileKey, cleanupError.getMessage(), cleanupError);
            }
            throw dbError;
        }

        // 7. Send analytical task to Redis Stream; file/entity retention (move basis) when delivery fails, return to real status
        boolean enqueueAccepted = analyzeStreamProducer.sendAnalyzeTask(savedResume.getId());

        long totalTime = System.currentTimeMillis() - startTime;
        log.info("Resumed profile completed: {}, resumeId={} - Total time spent: {}ms (disaggregate + storage + library)",
            fileName, savedResume.getId(), totalTime);

        // 8. Return result: Status is consistent with database reality, delivery failure is not disguised as PENDING
        return Map.of(
            "resume", Map.of(
                "id", savedResume.getId(),
                "filename", savedResume.getOriginalFilename(),
                "analyzeStatus", enqueueAccepted ? AsyncTaskStatus.PENDING.name() : AsyncTaskStatus.FAILED.name()
            ),
            "storage", Map.of(
                "fileKey", fileKey,
                "fileUrl", fileUrl,
                "resumeId", savedResume.getId()
            ),
            "enqueueAccepted", enqueueAccepted,
            "message", enqueueAccepted ? "" : "Resume saved, but analysis could not start. Try running it again.",
            "duplicate", false
        );
    }

    /**
     * Format file size as readable string
     */
    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + "B";
        if (bytes < 1024 * 1024) return String.format("%.1fKB", bytes / 1024.0);
        return String.format("%.1fMB", bytes / (1024.0 * 1024.0));
    }

    /**
     * Authenticate File Type
     */
    private void validateContentType(String contentType) {
        fileValidationService.validateContentTypeByList(
            contentType,
            appConfig.getAllowedTypes(),
            "Unsupported file type: " + contentType
        );
    }

    /**
     * Processing duplicate resumes
     */
    private Map<String, Object> handleDuplicateResume(ResumeEntity resume) {
        log.info("Repeated resumes detected, historical analysis returned: resumeID={}", resume.getId());

        // Get historical analysis
        Optional<ResumeAnalysisResponse> analysisOpt = persistenceService.getLatestAnalysisAsDTO(resume.getId());

        // Results analysed and returned directly
        // No analysis (may have failed earlier), return to current status
        return analysisOpt.map(resumeAnalysisResponse -> Map.of(
                "analysis", resumeAnalysisResponse,
                "storage", Map.of(
                        "fileKey", resume.getStorageKey() != null ? resume.getStorageKey() : "",
                        "fileUrl", resume.getStorageUrl() != null ? resume.getStorageUrl() : "",
                        "resumeId", resume.getId()
                ),
                "enqueueAccepted", true,
                "message", "Duplicate files detected, returned to existing analysis",
                "duplicate", true
        )).orElseGet(() -> Map.of(
                "resume", Map.of(
                        "id", resume.getId(),
                        "filename", resume.getOriginalFilename(),
                        "analyzeStatus", resume.getAnalyzeStatus() != null ? resume.getAnalyzeStatus().name() : AsyncTaskStatus.PENDING.name()
                ),
                "storage", Map.of(
                        "fileKey", resume.getStorageKey() != null ? resume.getStorageKey() : "",
                        "fileUrl", resume.getStorageUrl() != null ? resume.getStorageUrl() : "",
                        "resumeId", resume.getId()
                ),
                "enqueueAccepted", true,
                "message", "Duplicate files detected and returned to current curriculum vitae",
                "duplicate", true
        ));
    }

    /**
     * Re-analyse curriculum vitae (manual re-test)
     * IX. I.D. only, with database entities as the source of facts;
     * History text is empty when the consumer restores from RustFS and returns it
     *
     * @param resumeId Curricula vitae ID
     */
    public void reanalyze(Long resumeId) {
        resumeRepository.findById(resumeId)
            .orElseThrow(() -> new BusinessException(ErrorCode.RESUME_NOT_FOUND, "There's no resume."));

        log.info("Start reanalysing the curriculum vitae: resumeId={}", resumeId);

        transactionalExecutor.run(() -> {
            ResumeEntity resume = resumeRepository.findById(resumeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESUME_NOT_FOUND, "There's no resume."));
            resume.setAnalyzeStatus(AsyncTaskStatus.PENDING);
            resume.setAnalyzeError(null);
            resume.setAnalyzeAttemptId(null);
            resume.setAnalyzeUpdatedAt(java.time.LocalDateTime.now());
            resumeRepository.save(resume);
        });
        // Manually retry zero automatic recovery count
        resumeRepository.resetAnalyzeRecoveryCount(resumeId);

        // Send analysis task to Strem after submission of the transaction; failure to deliver must be felt by the caller
        if (!analyzeStreamProducer.sendAnalyzeTask(resumeId)) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Mission delivery failed. Please try again later.");
        }

        log.info("Reanalyse sent: resumeId={}", resumeId);
    }
}
