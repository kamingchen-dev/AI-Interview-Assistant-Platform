package interview.guide.modules.knowledgebase.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.infrastructure.file.FileHashService;
import interview.guide.infrastructure.file.FileStorageService;
import interview.guide.infrastructure.file.FileValidationService;
import interview.guide.infrastructure.file.KnowledgeBaseUploadLimiter;
import interview.guide.modules.knowledgebase.listener.VectorizeStreamProducer;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.model.VectorStatus;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.Optional;

/**
 * Knowledge base upload service
 * Process business logic for uploading and dissecting the knowledge base
 * Change to a quantitative step, achieved by Redis Stream
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseUploadService {

    private final KnowledgeBaseParseService parseService;
    private final KnowledgeBasePersistenceService persistenceService;
    private final FileStorageService storageService;
    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final FileValidationService fileValidationService;
    private final FileHashService fileHashService;
    private final VectorizeStreamProducer vectorizeStreamProducer;
    private final KnowledgeBaseUploadLimiter uploadLimiter;

    private static final long MAX_FILE_SIZE = 50 * 1024 * 1024; // 50MB

    /**
     * Uploading knowledge base files
     *
     * @param file Knowledge bank files
     * @param name Knowledge bank name (optional, extraction from filename if empty)
     * @param category Classification (optional)
     * @return Upload results and store information (including duplicate fields, indicating whether to upload again)
     */
    public Map<String, Object> uploadKnowledgeBase(MultipartFile file, String name, String category) {
        return uploadLimiter.execute(() -> doUploadKnowledgeBase(file, name, category));
    }

    private Map<String, Object> doUploadKnowledgeBase(
        MultipartFile file, String name, String category) {
        // 1. Authentication file
        fileValidationService.validateFile(file, MAX_FILE_SIZE, "Knowledge Base");

        String fileName = file.getOriginalFilename();
        log.info("Request for uploading the knowledge base: {}, Size: {} bytes, category: {}", fileName, file.getSize(), category);

        // 2. Authenticate File Type
        String contentType = parseService.detectContentType(file);
        validateContentType(contentType, fileName);

        // 3. Check whether the knowledge base exists (de-re-)
        String fileHash = fileHashService.calculateHash(file);
        Optional<KnowledgeBaseEntity> existingKb = knowledgeBaseRepository.findByFileHash(fileHash);
        if (existingKb.isPresent()) {
            log.info("Reciprocal knowledge base detected: hash ={}", fileHash);
            return persistenceService.handleDuplicateKnowledgeBase(existingKb.get().getId());
        }

        // 4. Save file to RustFS
        String fileKey = storageService.uploadKnowledgeBase(file);
        String fileUrl = storageService.getFileUrl(fileKey);
        log.info("The knowledge base is stored in RustFS: {}", fileKey);

        // 5. Saves the knowledge base metadata to the database (state PENDING); compensates for the removal of orphan objects in case of failure (fileKey, without deleting entity - no entity at this time)
        KnowledgeBaseEntity savedKb;
        try {
            savedKb = persistenceService.saveKnowledgeBase(file, name, category, fileKey, fileUrl, fileHash);
        } catch (Exception dbError) {
            compensateOrphanObject(fileKey, dbError);
            throw dbError;
        }

        // 6. Sends quantitative tasks to Redis Street (stepwork, text downloaded from RustFS).
        //    File and entity saved (based on manual retry and autorestoration) when delivery failed, returning only to the true FALED state
        boolean enqueueAccepted = vectorizeStreamProducer.sendVectorizeTask(savedKb.getId());

        log.info("Knowledge base upload completed: {}, kbId={}, enqueueAccepted={}", fileName, savedKb.getId(), enqueueAccepted);

        // 7. Return result: Status is consistent with database reality, delivery failure is not disguised as PENDING
        return Map.of(
            "knowledgeBase", Map.of(
                "id", savedKb.getId(),
                "name", savedKb.getName(),
                "category", savedKb.getCategory() != null ? savedKb.getCategory() : "",
                "fileSize", savedKb.getFileSize(),
                "vectorStatus", enqueueAccepted ? VectorStatus.PENDING.name() : VectorStatus.FAILED.name()
            ),
            "storage", Map.of(
                "fileKey", fileKey,
                "fileUrl", fileUrl
            ),
            "enqueueAccepted", enqueueAccepted,
            "message", enqueueAccepted ? "" : "File saved, but indexing could not start. Retry from the knowledge base.",
            "duplicate", false
        );
    }

    /**
     * S3 Compensation for successful database failure: delete orphan object by pressing fileKey.
     * The failure of compensation is recorded and does not cover the original business anomalies.
     */
    private void compensateOrphanObject(String fileKey, Exception originalError) {
        try {
            storageService.deleteKnowledgeBase(fileKey);
            log.warn("Database failure to save compensated for removing orphan object: fileKey={}", fileKey);
        } catch (Exception cleanupError) {
            log.error("The loss of orphan objects requires manual clean-up: fileKey={}, error={}",
                fileKey, cleanupError.getMessage(), cleanupError);
        }
    }

    /**
     * Authenticate File Type
     */
    private void validateContentType(String contentType, String fileName) {
        fileValidationService.validateContentType(
            contentType,
            fileName,
            fileValidationService::isKnowledgeBaseMimeType,
            fileValidationService::isMarkdownExtension,
            "Unsupported file type: " + contentType + ", type of support: PDF, DOCX, DOC, TXT, MD, etc."
        );
    }

    /**
     * Redirect to quantitative knowledge base (manual retry)
     * ID only delivers knowledge base, text being downloaded by consumers from RustFS
     *
     * @param kbId Knowledge base ID
     */
    public void revectorize(Long kbId) {
        KnowledgeBaseEntity kb = knowledgeBaseRepository.findById(kbId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Knowledge base does not exist"));

        if (kb.getStorageKey() == null || kb.getStorageKey().trim().isEmpty()
            || kb.getOriginalFilename() == null || kb.getOriginalFilename().trim().isEmpty()) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Knowledge base lacks stored information to re-quantify");
        }

        log.info("Starts to re-establish the Quantified Knowledge Base: kbID={}", kbId);

        // 1. Update status to PENDING and zero automatic recovery (manual retry to restore full recovery amount)
        persistenceService.updateVectorStatusToPending(kbId);
        knowledgeBaseRepository.resetVectorRecoveryCount(kbId);

        // 2. Sending to quantified tasks to Streat; the delivery failure must be perceived by the caller and not just write logs
        if (!vectorizeStreamProducer.sendVectorizeTask(kbId)) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Could not queue indexing. Please try again.");
        }

        log.info("Re-transmitted to Quantified Task: kbID={}", kbId);
    }
}
