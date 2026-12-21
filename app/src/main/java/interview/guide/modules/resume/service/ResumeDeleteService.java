package interview.guide.modules.resume.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.infrastructure.file.FileStorageService;
import interview.guide.modules.interview.service.InterviewPersistenceService;
import interview.guide.modules.resume.model.ResumeEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Curricula vitae delete service
 * Business logic for processing the deletion of curriculum vitae
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeDeleteService {

    private final ResumePersistenceService persistenceService;
    private final InterviewPersistenceService interviewPersistenceService;
    private final FileStorageService storageService;

    /**
     * Delete curriculum vitae
     *
     * @param id Curricula vitae ID
     * @throws I'm not sure I'm gonna be able to get you a full profile.
     */
    public void deleteResume(Long id) {
        log.info("Request to delete curriculum vitae received: id={}", id);

        // Retrieval information (used to delete stored files)
        ResumeEntity resume = persistenceService.findById(id)
            .orElseThrow(() -> new BusinessException(
                ErrorCode.RESUME_NOT_FOUND));

        // 1. Remove stored files (FileStorageService has built-in existence check)
        try {
            storageService.deleteResume(resume.getStorageKey());
        } catch (Exception e) {
            log.warn("Failed to delete stored file, continue to delete database records: {}", e.getMessage());
        }

        // 2. Delete interview session (with automatic deletion of interview answers)
        interviewPersistenceService.deleteSessionsByResumeId(id);

        // 3. Delete database records (including analytical records)
        persistenceService.deleteResume(id);

        log.info("Curricula vitae deleted: id={}", id);
    }
}
