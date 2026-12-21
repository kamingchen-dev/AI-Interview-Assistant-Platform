package interview.guide.modules.knowledgebase.service;

/**
 * Selects transparent retrieval parameters from the normalized query length.
 */
public class RetrievalPolicy {

  private final KnowledgeBaseQueryProperties.Search properties;

  public RetrievalPolicy(KnowledgeBaseQueryProperties properties) {
    this.properties = properties.getSearch();
  }

  public SearchParameters resolve(String query) {
    int queryLength = query.replaceAll("\\s+", "").length();
    if (queryLength <= properties.getShortQueryLength()) {
      return new SearchParameters(properties.getTopkShort(), properties.getMinScoreShort());
    }
    if (queryLength <= 12) {
      return new SearchParameters(properties.getTopkMedium(), properties.getMinScoreDefault());
    }
    return new SearchParameters(properties.getTopkLong(), properties.getMinScoreDefault());
  }

  public record SearchParameters(int topK, double minScore) {
  }
}
