package interview.guide.modules.resume.service;

import interview.guide.infrastructure.file.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Deletes resume records before removing the original object from storage. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeDeleteService {

    private final ResumePersistenceService persistenceService;
    private final FileStorageService storageService;

    public void deleteResume(Long id) {
        String storageKey = persistenceService.deleteResume(id);
        try {
            storageService.deleteResume(storageKey);
        } catch (Exception e) {
            log.warn("Resume records were deleted, but storage cleanup failed: id={}, fileKey={}",
                id, storageKey, e);
        }
        log.info("Resume deleted: id={}", id);
    }
}
