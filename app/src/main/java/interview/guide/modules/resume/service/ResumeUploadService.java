package interview.guide.modules.resume.service;

import interview.guide.common.config.AppConfigProperties;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.model.AsyncTaskStatus;
import interview.guide.infrastructure.file.FileHashService;
import interview.guide.infrastructure.file.FileStorageService;
import interview.guide.infrastructure.file.FileValidationService;
import interview.guide.modules.resume.listener.AnalyzeStreamProducer;
import interview.guide.modules.resume.model.ResumeEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Curricula vitae upload service
 * Business logic for processing curriculum vitae uploads and parsing
 * Queues asynchronous AI analysis via Redis Streams.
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
    private final FileHashService fileHashService;
    private final AnalyzeStreamProducer analyzeStreamProducer;

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024; // 10MB

    /**
     * Upload and analyse curriculum vitae (speech)
     *
     * @param file Curricula vitae
     * @return Upload results (analysis will be conducted in a heterogeneous manner)
     */
    public Map<String, Object> uploadAndAnalyze(MultipartFile file) {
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

        // 3. Check for an existing resume before parsing or writing to storage.
        String fileHash = fileHashService.calculateHash(file);
        Optional<ResumeEntity> existingResume = persistenceService.recordDuplicateUpload(fileHash);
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

        // 6. Save the pending resume. Each upload owns its object until the database insert succeeds.
        ResumeEntity savedResume;
        try {
            savedResume = persistenceService.saveResume(file, fileHash, resumeText, fileKey, fileUrl);
        } catch (DataIntegrityViolationException dbError) {
            removeRejectedUpload(fileKey);
            Optional<ResumeEntity> concurrentResume = persistenceService.recordDuplicateUpload(fileHash);
            if (concurrentResume.isPresent()) {
                return handleDuplicateResume(concurrentResume.get());
            }
            log.error("Resume insert failed without a matching stored file", dbError);
            throw new BusinessException(ErrorCode.RESUME_UPLOAD_FAILED, "Failed to save resume.", dbError);
        } catch (BusinessException dbError) {
            removeRejectedUpload(fileKey);
            throw dbError;
        } catch (RuntimeException dbError) {
            // A lost commit acknowledgement leaves the database outcome uncertain.
            log.warn("Retaining resume object after an uncertain database failure: fileKey={}", fileKey, dbError);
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

    private void removeRejectedUpload(String fileKey) {
        try {
            storageService.deleteResume(fileKey);
            log.info("Removed the resume object after a rejected insert: fileKey={}", fileKey);
        } catch (Exception cleanupError) {
            log.error("Failed to remove the resume object: fileKey={}", fileKey, cleanupError);
        }
    }

    private Map<String, Object> handleDuplicateResume(ResumeEntity resume) {
        log.info("Duplicate resume upload: resumeId={}", resume.getId());
        AsyncTaskStatus status = resume.getAnalyzeStatus();
        Map<String, Object> result = new HashMap<>();
        result.put("resume", Map.of(
            "id", resume.getId(),
            "filename", resume.getOriginalFilename(),
            "analyzeStatus", (status == null ? AsyncTaskStatus.PENDING : status).name()));
        result.put("storage", Map.of(
            "fileKey", resume.getStorageKey() == null ? "" : resume.getStorageKey(),
            "fileUrl", resume.getStorageUrl() == null ? "" : resume.getStorageUrl(),
            "resumeId", resume.getId()));
        result.put("enqueueAccepted", false);
        result.put("message", "Duplicate file detected. Returned the existing resume.");
        result.put("duplicate", true);
        persistenceService.getLatestAnalysisAsDTO(resume.getId())
            .ifPresent(analysis -> result.put("analysis", analysis));
        return result;
    }

    /**
     * Re-analyse curriculum vitae (manual re-test)
     * IX. I.D. only, with database entities as the source of facts;
     * History text is empty when the consumer restores from RustFS and returns it
     *
     * @param resumeId Curricula vitae ID
     */
    public void reanalyze(Long resumeId) {
        persistenceService.resetAnalysisForRetry(resumeId);

        // Publish after the reset transaction commits.
        if (!analyzeStreamProducer.sendAnalyzeTask(resumeId)) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Mission delivery failed. Please try again later.");
        }

        log.info("Reanalyse sent: resumeId={}", resumeId);
    }
}
