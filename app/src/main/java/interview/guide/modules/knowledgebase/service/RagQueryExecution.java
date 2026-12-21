package interview.guide.modules.knowledgebase.service;

import java.util.List;
import java.util.Map;

/**
 * Full execution trajectory for a RAG query.
 *
 * <p>For RAG evaluation (P1-01) and subsequent observability (P1-04): the behaviour of the open business portal remains unchanged,
 * Only the reloading portal that is clearly passed into the collector fills the structure.
 *
 * @param originalQuestion   Original question (trim)
 * @param rewrittenQuestion  Rewrited questions (unopened or failed to rewrite as original issues)
 * @param attemptedQueries   Query, in order of attempt
 * @param resolvedTopK       Top K (momentalized by question length)
 * @param resolvedMinScore   The parsing similitude threshold
 * @param retrievedDocs      Final search session, ranked
 * @param rewriteDurationMs  Query rewrite time-consuming
 * @param retrievalDurationMs Time-consuming search (with all candidates Query)
 * @param generationDurationMs Generate time-consuming
 * @param answer             Final answer (retention model denied; use fixed template when searching for hit)
 * @param outcome            ANSWERED / NO_RESULT / ERROR
 */
public record RagQueryExecution(
    String originalQuestion,
    String rewrittenQuestion,
    List<String> attemptedQueries,
    int resolvedTopK,
    double resolvedMinScore,
    List<RetrievedDoc> retrievedDocs,
    long rewriteDurationMs,
    long retrievalDurationMs,
    long generationDurationMs,
    String answer,
    String outcome
) {

  /**
   * Search for footage snapshots.
   *
   * @param rank     Snippet ranking (1 event)
   * @param text     Snippet full
   * @param score    Similarity fraction (from vector library metadata, possibly nud)
   * @param metadata Snippets metadata (including kb_id etc.)
   */
  public record RetrievedDoc(int rank, String text, Double score, Map<String, Object> metadata) {
  }
}
