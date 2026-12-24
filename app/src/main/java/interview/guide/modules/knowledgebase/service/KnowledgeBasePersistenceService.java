package interview.guide.modules.knowledgebase.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.model.VectorStatus;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseRepository;
import interview.guide.modules.knowledgebase.repository.VectorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.Objects;

/**
 * Sustainable services of the knowledge base
 * Database operations for all required services
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBasePersistenceService {

    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final VectorRepository vectorRepository;

    /**
     * Process duplicate knowledge base (updated access count)
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> handleDuplicateKnowledgeBase(Long kbId) {
        KnowledgeBaseEntity kb = knowledgeBaseRepository.findByIdForUpdate(kbId)
            .orElseThrow(() -> new BusinessException(ErrorCode.KNOWLEDGE_BASE_NOT_FOUND));
        log.info("Repeated knowledge base detected, returned recorded: kbID={}", kb.getId());

        // Updated access count (in-service)
        kb.incrementAccessCount();

        // Repetitious knowledge base vector data should already exist and need not be re-quantified; response compacts are consistent with new uploads
        return Map.of(
            "knowledgeBase", Map.of(
                "id", kb.getId(),
                "name", kb.getName(),
                "category", kb.getCategory() != null ? kb.getCategory() : "",
                "fileSize", kb.getFileSize(),
                "vectorStatus", kb.getVectorStatus() != null ? kb.getVectorStatus().name() : "PENDING"
            ),
            "storage", Map.of(
                "fileKey", kb.getStorageKey() != null ? kb.getStorageKey() : "",
                "fileUrl", kb.getStorageUrl() != null ? kb.getStorageUrl() : ""
            ),
            "enqueueAccepted", false,
            "message", "Duplicate files detected and returned to the existing knowledge base",
            "duplicate", true
        );
    }

    /**
     * Update the snapshot after a quantitative success (independent short-line caller guarantee): number of Chunk, strategy JSON, time of completion.
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateVectorizationSnapshot(Long knowledgeBaseId, int chunkCount, String vectorConfig) {
        knowledgeBaseRepository.findById(knowledgeBaseId).ifPresent(kb -> {
            kb.setChunkCount(chunkCount);
            kb.setVectorConfig(vectorConfig);
            kb.setVectorizedAt(java.time.LocalDateTime.now());
            kb.setVectorUpdatedAt(java.time.LocalDateTime.now());
            knowledgeBaseRepository.save(kb);
        });
    }

    /**
     * Verify execution generations after locking the knowledge base and raise the atomic temporary vector with the write-up profile snapshot.
     * Ebeding has been completed before calling and will not be entering this database service.
     */
    @Transactional(rollbackFor = Exception.class)
    public void activateVectorJobAndUpdateSnapshot(Long knowledgeBaseId, String attemptId,
                                                    String jobId, int chunkCount,
                                                    String vectorConfig) {
        KnowledgeBaseEntity kb = knowledgeBaseRepository.findByIdForUpdate(knowledgeBaseId)
            .orElseThrow(() -> new BusinessException(ErrorCode.KNOWLEDGE_BASE_NOT_FOUND));
        if (kb.getVectorStatus() != VectorStatus.PROCESSING
            || !Objects.equals(kb.getVectorAttemptId(), attemptId)) {
            throw new BusinessException(ErrorCode.KNOWLEDGE_BASE_VECTORIZATION_FAILED,
                "The authority to quantify tasks has expired");
        }
        vectorRepository.deleteByKnowledgeBaseId(knowledgeBaseId);
        vectorRepository.promoteVectorJob(knowledgeBaseId, jobId);
        kb.setChunkCount(chunkCount);
        kb.setVectorConfig(vectorConfig);
        kb.setVectorizedAt(java.time.LocalDateTime.now());
        kb.setVectorUpdatedAt(java.time.LocalDateTime.now());
        knowledgeBaseRepository.save(kb);
    }

    /**
     * Save New Knowledge Database metadata to database
     */
    @Transactional(rollbackFor = Exception.class)
    public KnowledgeBaseEntity saveKnowledgeBase(MultipartFile file, String name, String category,
                                                  String storageKey, String storageUrl, String fileHash) {
        try {
            KnowledgeBaseEntity kb = new KnowledgeBaseEntity();
            kb.setFileHash(fileHash);
            kb.setName(name != null && !name.trim().isEmpty() ? name : extractNameFromFilename(file.getOriginalFilename()));
            kb.setCategory(category != null && !category.trim().isEmpty() ? category.trim() : null);
            kb.setOriginalFilename(file.getOriginalFilename());
            kb.setFileSize(file.getSize());
            kb.setContentType(file.getContentType());
            kb.setStorageKey(storageKey);
            kb.setStorageUrl(storageUrl);
            // Initialization of progress time: NULL is excluded from the threshold of stale scan, leading to PENDING never being restored
            kb.setVectorUpdatedAt(java.time.LocalDateTime.now());

            KnowledgeBaseEntity saved = knowledgeBaseRepository.save(kb);
            log.info("Knowledge base saved: id={}, name={}, category={}, hash={}", saved.getId(), saved.getName(), saved.getCategory(), fileHash);
            return saved;
        } catch (Exception e) {
            log.error("Failed to save knowledge base: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to save knowledge base");
        }
    }

    /**
     * Update knowledge base to Quantified Status PENDING
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateVectorStatusToPending(Long kbId) {
        KnowledgeBaseEntity kb = knowledgeBaseRepository.findById(kbId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Knowledge base does not exist"));

        kb.setVectorStatus(VectorStatus.PENDING);
        kb.setVectorError(null);
        kb.setVectorAttemptId(null);
        kb.setVectorUpdatedAt(java.time.LocalDateTime.now());
        knowledgeBaseRepository.save(kb);

        log.info("Knowledge base quantified status updated to PENDING: kbID={}", kbId);
    }

    /**
     * Extract knowledge bank names from file names (remove extensions)
     */
    private String extractNameFromFilename(String filename) {
        if (filename == null || filename.isEmpty()) {
            return "Unnamed Knowledge Bank";
        }
        int lastDot = filename.lastIndexOf('.');
        if (lastDot > 0) {
            return filename.substring(0, lastDot);
        }
        return filename;
    }
}
