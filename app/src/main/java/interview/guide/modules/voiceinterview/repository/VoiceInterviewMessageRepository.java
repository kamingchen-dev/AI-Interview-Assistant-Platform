package interview.guide.modules.voiceinterview.repository;

import interview.guide.modules.voiceinterview.model.VoiceInterviewMessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Voice interview newsRepository
 */
@Repository
public interface VoiceInterviewMessageRepository extends JpaRepository<VoiceInterviewMessageEntity, Long> {

    /**
     * Find all messages according to Session ID, in ascending order of number
     */
    List<VoiceInterviewMessageEntity> findBySessionIdOrderBySequenceNumAsc(Long sessionId);

    List<VoiceInterviewMessageEntity> findBySessionIdAndMessageTypeNotOrderBySequenceNumAsc(
        Long sessionId, String messageType);

    /**
     * Reads the non-SUMMARY messages from the nearest window in reverse by page (P1-06 with a border loaded).
     */
    List<VoiceInterviewMessageEntity> findBySessionIdAndMessageTypeNotOrderBySequenceNumDesc(
        Long sessionId, String messageType, Pageable pageable);

    /**
     * Reads the message to the abstract (excluding SUMMARY) in ascending order to the size of the case, Pageable limits the volume of individual summaries.
     */
    List<VoiceInterviewMessageEntity> findBySessionIdAndMessageTypeNotAndSequenceNumGreaterThanAndSequenceNumLessThanOrderBySequenceNumAsc(
        Long sessionId, String messageType, Integer sequenceNumAfter, Integer sequenceNumBefore,
        Pageable pageable);

    /**
     * Positioning excludes SUMMARY from the N message (OFFSET/LIMIT 1) for the movement of the old SUMMARY line to the boundary.
     */
    List<VoiceInterviewMessageEntity> findBySessionIdAndMessageTypeNotOrderBySequenceNumAsc(
        Long sessionId, String messageType, Pageable pageable);

    Optional<VoiceInterviewMessageEntity>
        findFirstBySessionIdAndUserRecognizedTextIsNullAndAiGeneratedTextIsNotNullOrderBySequenceNumDesc(
            Long sessionId);

    long countBySessionId(Long sessionId);

    long countBySessionIdAndMessageTypeNot(Long sessionId, String messageType);

    void deleteBySessionId(Long sessionId);

    Optional<VoiceInterviewMessageEntity> findFirstBySessionIdAndMessageTypeOrderBySequenceNumAsc(
        Long sessionId, String messageType);

}
