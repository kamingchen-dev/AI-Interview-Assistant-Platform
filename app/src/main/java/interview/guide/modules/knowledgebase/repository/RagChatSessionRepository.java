package interview.guide.modules.knowledgebase.repository;

import interview.guide.modules.knowledgebase.model.RagChatSessionEntity;
import interview.guide.modules.knowledgebase.model.RagChatSessionEntity.SessionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * RAG Chat SessionRepository
 */
@Repository
public interface RagChatSessionRepository extends JpaRepository<RagChatSessionEntity, Long> {

    /**
     * Fetch all active sessions in the update time reverse
     */
    List<RagChatSessionEntity> findByStatusOrderByUpdatedAtDesc(SessionStatus status);

    /**
     * Get All Sessions (in Inverted Time)
     */
    List<RagChatSessionEntity> findAllByOrderByUpdatedAtDesc();

    /**
     * Get all sessions (sort by top state and update time: top in front and then in order of update time)
     */
    @Query("SELECT s FROM RagChatSessionEntity s ORDER BY s.isPinned DESC, s.updatedAt DESC")
    List<RagChatSessionEntity> findAllOrderByPinnedAndUpdatedAtDesc();

    /** Delete the association of the specified knowledge base, and keep the session, the history message and the rest of the knowledge base. */
    @Modifying
    @Query(value = "DELETE FROM rag_session_knowledge_bases WHERE knowledge_base_id = :kbId",
        nativeQuery = true)
    int deleteKnowledgeBaseLinks(@Param("kbId") Long knowledgeBaseId);

    /**
     * Get Session Details (with message list and knowledge base)
     * Note: use DISTINCT to avoid duplicate data from Cartesian.
     */
    @Query("SELECT DISTINCT s FROM RagChatSessionEntity s LEFT JOIN FETCH s.knowledgeBases WHERE s.id = :id")
    Optional<RagChatSessionEntity> findByIdWithMessagesAndKnowledgeBases(@Param("id") Long id);

    /**
     * Get Sessions (with Knowledge Base, No Message)
     */
    @Query("SELECT s FROM RagChatSessionEntity s LEFT JOIN FETCH s.knowledgeBases WHERE s.id = :id")
    Optional<RagChatSessionEntity> findByIdWithKnowledgeBases(@Param("id") Long id);
}
