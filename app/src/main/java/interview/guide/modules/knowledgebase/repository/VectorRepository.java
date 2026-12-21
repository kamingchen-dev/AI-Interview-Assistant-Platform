package interview.guide.modules.knowledgebase.repository;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Repository
 * Responsible for the correction of vector data.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class VectorRepository {

    private final JdbcTemplate jdbcTemplate;

    public long activeEmbeddingEpoch() {
        return jdbcTemplate.queryForObject("SELECT embedding_epoch FROM llm_global_setting WHERE id=1", Long.class);
    }

    /**
     * Remove all vector data from the specified knowledge base
     * Direct delete with SQL, use database indexing and deletion capability
     * <p>
     * Spring AI PgVectorStore default table named vector_store, metadata stored in metadata field (JSONB type)
     *
     * @param knowledgeBaseId Knowledge base ID
     * @return Number of rows removed
     */
    public int deleteByKnowledgeBaseId(Long knowledgeBaseId) {
        log.info("Start deleting knowledge base vector data: kbID={}", knowledgeBaseId);

        /*
         * Note:
         * 1. The metadata field is a json type and the jsonb_exists function is not supported.
         * 2. Use metada->'key'IS NOT NULL as an alternative key for sexual check, which is valid under json/jsonb.
         * 3. This is a way to avoid the PostgreSQL 's' operator and not cause JDBC placeholders to clash.
         */
        String sql = """
            DELETE FROM vector_store
            WHERE metadata->>'kb_id' = ?
               OR (metadata->>'kb_id_long' IS NOT NULL AND (metadata->>'kb_id_long')::bigint = ?)
            """;

        try {
            // First parameter to String Match kb_id, second parameter to keep Long Match
            int deletedRows = jdbcTemplate.update(sql, knowledgeBaseId.toString(), knowledgeBaseId);

            if (deletedRows > 0) {
                log.info("Successfully deleted knowledge base vector data: kbID={}, delete rows ={}", knowledgeBaseId, deletedRows);
            } else {
                log.info("No vector data found, no deletion required: kbID={}", knowledgeBaseId);
            }

            return deletedRows;

        } catch (Exception e) {
            log.error("Failed to execute delete vector SQL: kbID={}, error={}", knowledgeBaseId, e.getMessage(), e);
            // Throwing out an anomaly to trigger a rollback.
            throw new BusinessException(ErrorCode.KNOWLEDGE_BASE_DELETE_FAILED, "Failed to delete vector data");
        }
    }

    /**
     * Deletes the temporary vector data specified for the quantitative task.
     */
    public int deleteByVectorJobId(String jobId) {
        String sql = """
            DELETE FROM vector_store
            WHERE metadata->>'kb_vector_job_id' = ?
            """;
        try {
            int deletedRows = jdbcTemplate.update(sql, jobId);
            log.info("Cleared provisional vector data: jobId={}, delete rows ={}", jobId, deletedRows);
            return deletedRows;
        } catch (Exception e) {
            log.error("Failed to clean provisional vector data: jobId={}, error={}", jobId, e.getMessage(), e);
            throw new BusinessException(
                ErrorCode.KNOWLEDGE_BASE_VECTORIZATION_FAILED, "Failed to clean temporary vector data");
        }
    }

    /**
     * Upgrading the temporary vector task to the current knowledge base of official vector data.
     */
    public int promoteVectorJob(Long knowledgeBaseId, String jobId) {
        String sql = """
            UPDATE vector_store
            SET metadata = (jsonb_set(
                    metadata::jsonb,
                    '{kb_id}',
                    to_jsonb(?::text),
                    true
                ) - 'kb_vector_job_id' - 'kb_target_id')::json
            WHERE metadata->>'kb_vector_job_id' = ?
            """;
        try {
            int updatedRows = jdbcTemplate.update(sql, knowledgeBaseId.toString(), jobId);
            log.info("Temporary vector data has been upgraded to official data: kbID={}, jobId={}, update line ={}",
                knowledgeBaseId, jobId, updatedRows);
            return updatedRows;
        } catch (Exception e) {
            log.error("Failed to upgrade temporary vector data: kbID={}, jobId={}, error={}",
                knowledgeBaseId, jobId, e.getMessage(), e);
            throw new BusinessException(
                ErrorCode.KNOWLEDGE_BASE_VECTORIZATION_FAILED, "Failed to raise temporary vector data");
        }
    }
}
