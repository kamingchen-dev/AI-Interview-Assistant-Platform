package interview.guide.modules.knowledgebase.repository;

import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionEntity;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseQuestionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface KnowledgeBaseQuestionRepository extends JpaRepository<KnowledgeBaseQuestionEntity, Long> {

  List<KnowledgeBaseQuestionEntity> findByKnowledgeBase_IdOrderByUpdatedAtDesc(Long knowledgeBaseId);

  List<KnowledgeBaseQuestionEntity> findByKnowledgeBase_IdAndStatusOrderByUpdatedAtDesc(
      Long knowledgeBaseId, KnowledgeBaseQuestionStatus status);

  List<KnowledgeBaseQuestionEntity> findTop50ByKnowledgeBase_IdAndSkillIdAndDifficultyOrderByUpdatedAtDesc(
      Long knowledgeBaseId, String skillId, String difficulty);

  List<KnowledgeBaseQuestionEntity> findByKnowledgeBase_IdAndSkillIdAndDifficultyAndStatusOrderByUpdatedAtDesc(
      Long knowledgeBaseId,
      String skillId,
      String difficulty,
      KnowledgeBaseQuestionStatus status
  );

  List<KnowledgeBaseQuestionEntity> findByKnowledgeBase_IdAndSkillIdAndDifficulty(Long knowledgeBaseId,
                                                                                    String skillId,
                                                                                    String difficulty);

  /**
   * The subject is screened in the knowledge base in a difficult manner (skillId is not defined, because the knowledge base title skillId is the default value).
   */
  List<KnowledgeBaseQuestionEntity> findByKnowledgeBase_IdAndDifficulty(Long knowledgeBaseId, String difficulty);

  List<KnowledgeBaseQuestionEntity> findTop20ByKnowledgeBase_IdAndDifficultyOrderByUpdatedAtDesc(
      Long knowledgeBaseId, String difficulty);

  /**
   * Enabled topics under the knowledge base + Difficulty + Direction (category) for starting a knowledge base interview.
   */
  List<KnowledgeBaseQuestionEntity> findByKnowledgeBase_IdAndDifficultyAndCategoryAndStatusOrderByUpdatedAtDesc(
      Long knowledgeBaseId,
      String difficulty,
      String category,
      KnowledgeBaseQuestionStatus status
  );

  /**
   * With the hard-to-be knowledge base, capegory indicates that it covers all directions.
   */
  List<KnowledgeBaseQuestionEntity> findByKnowledgeBase_IdAndDifficultyAndStatusOrderByUpdatedAtDesc(
      Long knowledgeBaseId,
      String difficulty,
      KnowledgeBaseQuestionStatus status
  );

  /**
   * Lists the directions (including numbers) that have occurred under a knowledge base for the front end drop.
   * Only topics with non-empty captory are counted, down by number of occurrences.
   */
  @Query("select q.category as category, count(q) as count "
      + "from KnowledgeBaseQuestionEntity q "
      + "where q.knowledgeBase.id = :kbId and q.category is not null and q.category <> '' "
      + "group by q.category order by count(q) desc, q.category asc")
  List<CategoryCount> findCategoryCounts(@Param("kbId") Long knowledgeBaseId);

  interface CategoryCount {
    String getCategory();

    Long getCount();
  }

  @Modifying
  @Query("DELETE FROM KnowledgeBaseQuestionEntity q WHERE q.knowledgeBase.id = :kbId AND q.status = :status")
  int deleteByKnowledgeBaseAndStatus(@Param("kbId") Long kbId,
                                     @Param("status") KnowledgeBaseQuestionStatus status);

  /** Clear all topics when deleting the knowledge base. */
  @Modifying
  @Query("DELETE FROM KnowledgeBaseQuestionEntity q WHERE q.knowledgeBase.id = :kbId")
  int deleteByKnowledgeBaseId(@Param("kbId") Long knowledgeBaseId);
}
