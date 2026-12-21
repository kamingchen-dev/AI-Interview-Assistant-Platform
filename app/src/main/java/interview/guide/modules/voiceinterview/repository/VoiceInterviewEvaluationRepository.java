package interview.guide.modules.voiceinterview.repository;

import interview.guide.modules.voiceinterview.model.VoiceInterviewEvaluationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Voice interview evaluationRepository
 */
@Repository
public interface VoiceInterviewEvaluationRepository extends JpaRepository<VoiceInterviewEvaluationEntity, Long> {

    /**
     * Finding results based on session ID (one-to-one relationship)
     */
    Optional<VoiceInterviewEvaluationEntity> findBySessionId(Long sessionId);
}
