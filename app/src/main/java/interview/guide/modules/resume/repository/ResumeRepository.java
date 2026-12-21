package interview.guide.modules.resume.repository;

import interview.guide.modules.resume.model.ResumeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import java.util.List;
import java.time.LocalDateTime;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import jakarta.persistence.LockModeType;

/**
 * Repository
 */
@Repository
public interface ResumeRepository extends JpaRepository<ResumeEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ResumeEntity r WHERE r.id = :id")
    Optional<ResumeEntity> findByIdForUpdate(@Param("id") Long id);

    /**
     * Find curriculum vitae based on the Hash file (for weighting)
     */
    Optional<ResumeEntity> findByFileHash(String fileHash);

    /**
     * Check the file for Hash.
     */
    boolean existsByFileHash(String fileHash);

    // = = = = P1-07 Conditional Update (end not covered, multiple instance safe) ==========

    /** PENDING  PROCOESSING condition, return success */
    @Transactional
    @Modifying
    @Query("UPDATE ResumeEntity r SET r.analyzeStatus = 'PROCESSING', "
        + "r.analyzeAttemptId = :attemptId, r.analyzeUpdatedAt = :now "
        + "WHERE r.id = :id AND r.analyzeStatus = 'PENDING'")
    int tryMarkAnalyzeProcessing(@Param("id") Long id, @Param("attemptId") String attemptId,
                                 @Param("now") LocalDateTime now);

    /** Heart beat: Still processing is the time to move forward */
    @Transactional
    @Modifying
    @Query("UPDATE ResumeEntity r SET r.analyzeUpdatedAt = :now "
        + "WHERE r.id = :id AND r.analyzeStatus = 'PROCESSING' "
        + "AND r.analyzeAttemptId = :attemptId")
    int heartbeatAnalyzeProcessing(@Param("id") Long id, @Param("attemptId") String attemptId,
                                   @Param("now") LocalDateTime now);

    /** PROCESSING  COMPLETED(non-PROCESSING no-op) */
    @Transactional
    @Modifying
    @Query("UPDATE ResumeEntity r SET r.analyzeStatus = 'COMPLETED', r.analyzeError = null, "
        + "r.analyzeAttemptId = null, r.analyzeUpdatedAt = :now "
        + "WHERE r.id = :id AND r.analyzeStatus = 'PROCESSING' "
        + "AND r.analyzeAttemptId = :attemptId")
    int completeAnalyzeIfProcessing(@Param("id") Long id, @Param("attemptId") String attemptId,
                                    @Param("now") LocalDateTime now);

    /** Current execution sub-procedure PROCESSING — FALED. */
    @Transactional
    @Modifying
    @Query("UPDATE ResumeEntity r SET r.analyzeStatus = 'FAILED', r.analyzeError = :error, "
        + "r.analyzeAttemptId = null, r.analyzeUpdatedAt = :now "
        + "WHERE r.id = :id AND r.analyzeStatus = 'PROCESSING' "
        + "AND r.analyzeAttemptId = :attemptId")
    int failAnalyzeIfProcessing(@Param("id") Long id, @Param("attemptId") String attemptId,
                                @Param("error") String error, @Param("now") LocalDateTime now);

    /** • The outstanding PENDING FALED, which is used by producers or has failed to resume the re-payment. */
    @Transactional
    @Modifying
    @Query("UPDATE ResumeEntity r SET r.analyzeStatus = 'FAILED', r.analyzeError = :error, "
        + "r.analyzeAttemptId = null, r.analyzeUpdatedAt = :now "
        + "WHERE r.id = :id AND r.analyzeStatus = 'PENDING'")
    int failAnalyzeIfPending(@Param("id") Long id, @Param("error") String error,
                             @Param("now") LocalDateTime now);

    /** PROCESSING * PendING (retry reset) */
    @Transactional
    @Modifying
    @Query("UPDATE ResumeEntity r SET r.analyzeStatus = 'PENDING', r.analyzeAttemptId = null, "
        + "r.analyzeUpdatedAt = :now WHERE r.id = :id AND r.analyzeStatus = 'PROCESSING' "
        + "AND r.analyzeAttemptId = :attemptId")
    int resetAnalyzeToPending(@Param("id") Long id, @Param("attemptId") String attemptId,
                              @Param("now") LocalDateTime now);

    /** Restore pre-drop atomic propulsion time (pending pre-threshold) */
    @Transactional
    @Modifying
    @Query("UPDATE ResumeEntity r SET r.analyzeUpdatedAt = :now WHERE r.id = :id AND r.analyzeStatus = 'PENDING' AND r.analyzeUpdatedAt < :threshold")
    int touchQueuedAnalyzeForRecovery(@Param("id") Long id, @Param("threshold") LocalDateTime threshold, @Param("now") LocalDateTime now);

    /** PROCESSING No Progress Super-threshold  PENDING */
    @Transactional
    @Modifying
    @Query("UPDATE ResumeEntity r SET r.analyzeStatus = 'PENDING', r.analyzeAttemptId = null, "
        + "r.analyzeUpdatedAt = :now WHERE r.id = :id AND r.analyzeStatus = 'PROCESSING' "
        + "AND r.analyzeUpdatedAt < :threshold")
    int resetStaleAnalyzeProcessing(@Param("id") Long id, @Param("threshold") LocalDateTime threshold, @Param("now") LocalDateTime now);

    /** Restore Count +1 */
    @Transactional
    @Modifying
    @Query("UPDATE ResumeEntity r SET r.analyzeRecoveryCount = r.analyzeRecoveryCount + 1 WHERE r.id = :id")
    int incrementAnalyzeRecoveryCount(@Param("id") Long id);

    /** Manual re-try zero recovery count */
    @Transactional
    @Modifying
    @Query("UPDATE ResumeEntity r SET r.analyzeRecoveryCount = 0 WHERE r.id = :id")
    int resetAnalyzeRecoveryCount(@Param("id") Long id);

    /** Blocked task scan (with ceiling per round) */
    @Query("SELECT r FROM ResumeEntity r WHERE r.analyzeStatus = :status AND r.analyzeUpdatedAt < :threshold ORDER BY r.analyzeUpdatedAt ASC")
    List<ResumeEntity> findStaleByAnalyzeStatus(@Param("status") interview.guide.common.model.AsyncTaskStatus status,
                                                @Param("threshold") LocalDateTime threshold,
                                                Pageable pageable);
}
