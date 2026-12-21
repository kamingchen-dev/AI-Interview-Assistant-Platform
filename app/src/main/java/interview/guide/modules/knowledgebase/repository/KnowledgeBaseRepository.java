package interview.guide.modules.knowledgebase.repository;

import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.model.QuestionGenStatus;
import interview.guide.modules.knowledgebase.model.VectorStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * KnowledgeBaseRepository
 */
@Repository
public interface KnowledgeBaseRepository extends JpaRepository<KnowledgeBaseEntity, Long> {

    /**
     * Search the knowledge base from the file Hash (for weighting)
     */
    Optional<KnowledgeBaseEntity> findByFileHash(String fileHash);

    /**
     * Lock the knowledge base row to enable topic generation status migration for collusiveization of the same knowledge base.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT k FROM KnowledgeBaseEntity k WHERE k.id = :id")
    Optional<KnowledgeBaseEntity> findByIdForUpdate(@Param("id") Long id);

    /**
     * Check the file for Hash.
     */
    boolean existsByFileHash(String fileHash);

    /**
     * Find all knowledge banks in upload time reverse order
     */
    List<KnowledgeBaseEntity> findAllByOrderByUploadedAtDesc();

    /**
     * Get all different categories
     */
    @Query("SELECT DISTINCT k.category FROM KnowledgeBaseEntity k WHERE k.category IS NOT NULL ORDER BY k.category")
    List<String> findAllCategories();

    /**
     * Find knowledge base by category
     */
    List<KnowledgeBaseEntity> findByCategoryOrderByUploadedAtDesc(String category);

    /**
     * Find unclassified knowledge base
     */
    List<KnowledgeBaseEntity> findByCategoryIsNullOrderByUploadedAtDesc();

    /**
     * Search vaguely by name or filename (without case-sensitive)
     */
    @Query("SELECT k FROM KnowledgeBaseEntity k WHERE LOWER(k.name) LIKE LOWER(CONCAT('%', :keyword, '%')) OR LOWER(k.originalFilename) LIKE LOWER(CONCAT('%', :keyword, '%')) ORDER BY k.uploadedAt DESC")
    List<KnowledgeBaseEntity> searchByKeyword(@Param("keyword") String keyword);

    /**
     * Sort by File Size
     */
    List<KnowledgeBaseEntity> findAllByOrderByFileSizeDesc();

    /**
     * Sort by number of visits
     */
    List<KnowledgeBaseEntity> findAllByOrderByAccessCountDesc();

    /**
     * Sort by number of questions
     */
    List<KnowledgeBaseEntity> findAllByOrderByQuestionCountDesc();

    // == sync, corrected by elderman == ====================

    /**
     * Bulk increase of the knowledge base question count
     * @param ids Knowledge bank ID list
     * @return Number of updated lines
     */
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity k SET k.questionCount = k.questionCount + 1 WHERE k.id IN :ids")
    int incrementQuestionCountBatch(@Param("ids") List<Long> ids);

    // == sync, corrected by elderman == ====================

    /**
     * Number of statistical questions
     */
    @Query("SELECT COALESCE(SUM(k.questionCount), 0) FROM KnowledgeBaseEntity k")
    long sumQuestionCount();

    /**
     * Total number of statistical visits
     */
    @Query("SELECT COALESCE(SUM(k.accessCount), 0) FROM KnowledgeBaseEntity k")
    long sumAccessCount();

    /**
     * Number by quantitative status
     */
    long countByVectorStatus(VectorStatus vectorStatus);

    /**
     * Find knowledge base by quantitative status (inverted by upload time)
     */
    List<KnowledgeBaseEntity> findByVectorStatusOrderByUploadedAtDesc(VectorStatus vectorStatus);

    @Query("SELECT k FROM KnowledgeBaseEntity k "
        + "WHERE k.questionGenStatus = :status "
        + "AND (k.questionGenUpdatedAt IS NULL OR k.questionGenUpdatedAt < :threshold)")
    List<KnowledgeBaseEntity> findStaleQuestionGenerationTasks(
        @Param("status") QuestionGenStatus status,
        @Param("threshold") LocalDateTime threshold);

    // = = = = P1-07 Conditional Update (end not covered, multiple instance safe) ==========

    /** PENDING  PROCOESSING condition, return success */
    @Transactional
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity kb SET kb.vectorStatus = 'PROCESSING', "
        + "kb.vectorAttemptId = :attemptId, kb.vectorUpdatedAt = :now "
        + "WHERE kb.id = :id AND kb.vectorStatus = 'PENDING'")
    int tryMarkVectorProcessing(@Param("id") Long id,
                                @Param("attemptId") String attemptId,
                                @Param("now") LocalDateTime now);

    /** Heart beat: Still processing is the time to move forward */
    @Transactional
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity kb SET kb.vectorUpdatedAt = :now "
        + "WHERE kb.id = :id AND kb.vectorStatus = 'PROCESSING' "
        + "AND kb.vectorAttemptId = :attemptId")
    int heartbeatVectorProcessing(@Param("id") Long id,
                                  @Param("attemptId") String attemptId,
                                  @Param("now") LocalDateTime now);

    /** PROCESSING  COMPLETED(non-PROCESSING no-op) */
    @Transactional
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity kb SET kb.vectorStatus = 'COMPLETED', "
        + "kb.vectorError = null, kb.vectorAttemptId = null, kb.vectorUpdatedAt = :now "
        + "WHERE kb.id = :id AND kb.vectorStatus = 'PROCESSING' "
        + "AND kb.vectorAttemptId = :attemptId")
    int completeVectorIfProcessing(@Param("id") Long id,
                                   @Param("attemptId") String attemptId,
                                   @Param("now") LocalDateTime now);

    /** Current execution sub-procedure PROCESSING — FALED. */
    @Transactional
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity kb SET kb.vectorStatus = 'FAILED', "
        + "kb.vectorError = :error, kb.vectorAttemptId = null, kb.vectorUpdatedAt = :now "
        + "WHERE kb.id = :id AND kb.vectorStatus = 'PROCESSING' "
        + "AND kb.vectorAttemptId = :attemptId")
    int failVectorIfProcessing(@Param("id") Long id,
                               @Param("attemptId") String attemptId,
                               @Param("error") String error,
                               @Param("now") LocalDateTime now);

    /** • The outstanding PENDING FALED, which is used by producers or has failed to resume the re-payment. */
    @Transactional
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity kb SET kb.vectorStatus = 'FAILED', "
        + "kb.vectorError = :error, kb.vectorAttemptId = null, kb.vectorUpdatedAt = :now "
        + "WHERE kb.id = :id AND kb.vectorStatus = 'PENDING'")
    int failVectorIfPending(@Param("id") Long id,
                            @Param("error") String error,
                            @Param("now") LocalDateTime now);

    /** PROCESSING * PendING (retry reset) */
    @Transactional
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity kb SET kb.vectorStatus = 'PENDING', "
        + "kb.vectorAttemptId = null, kb.vectorUpdatedAt = :now "
        + "WHERE kb.id = :id AND kb.vectorStatus = 'PROCESSING' "
        + "AND kb.vectorAttemptId = :attemptId")
    int resetVectorToPending(@Param("id") Long id,
                             @Param("attemptId") String attemptId,
                             @Param("now") LocalDateTime now);

    /** Restore pre-sending atomic propulsion time (pending before threshold) and ensure only one replenishment in the same period */
    @Transactional
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity kb SET kb.vectorUpdatedAt = :now WHERE kb.id = :id AND kb.vectorStatus = 'PENDING' AND kb.vectorUpdatedAt < :threshold")
    int touchQueuedVectorForRecovery(@Param("id") Long id,
                                     @Param("threshold") LocalDateTime threshold,
                                     @Param("now") LocalDateTime now);

    /** PROCESSING No Progress Super-threshold  PENDING (restoration pre-conditions reset) */
    @Transactional
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity kb SET kb.vectorStatus = 'PENDING', "
        + "kb.vectorAttemptId = null, kb.vectorUpdatedAt = :now "
        + "WHERE kb.id = :id AND kb.vectorStatus = 'PROCESSING' "
        + "AND kb.vectorUpdatedAt < :threshold")
    int resetStaleVectorProcessing(@Param("id") Long id,
                                   @Param("threshold") LocalDateTime threshold,
                                   @Param("now") LocalDateTime now);

    /** Restore Count +1, read in findById when returning update; this is only self-incremented */
    @Transactional
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity kb SET kb.vectorRecoveryCount = kb.vectorRecoveryCount + 1 WHERE kb.id = :id")
    int incrementVectorRecoveryCount(@Param("id") Long id);

    /** Manual re-try zero recovery count */
    @Transactional
    @Modifying
    @Query("UPDATE KnowledgeBaseEntity kb SET kb.vectorRecoveryCount = 0 WHERE kb.id = :id")
    int resetVectorRecoveryCount(@Param("id") Long id);

    /** Blocked task scan (with ceiling per round) */
    @Query("SELECT kb FROM KnowledgeBaseEntity kb WHERE kb.vectorStatus = :status AND kb.vectorUpdatedAt < :threshold ORDER BY kb.vectorUpdatedAt ASC")
    java.util.List<KnowledgeBaseEntity> findStaleByVectorStatus(@Param("status") VectorStatus status,
                                                                @Param("threshold") LocalDateTime threshold,
                                                                Pageable pageable);
}
