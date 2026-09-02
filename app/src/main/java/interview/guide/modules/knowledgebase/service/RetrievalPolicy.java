package interview.guide.modules.knowledgebase.service;

import org.springframework.stereotype.Component;

/**
 * Selects transparent retrieval parameters from the normalized query length.
 */
@Component
public class RetrievalPolicy {

  private final KnowledgeBaseQueryProperties.Search properties;

  public RetrievalPolicy(KnowledgeBaseQueryProperties properties) {
    this.properties = properties.getSearch();
  }

  public SearchParameters resolve(String query) {
    int queryLength = query.replaceAll("\\s+", "").length();
    if (queryLength <= properties.getShortQueryMaxLength()) {
      return new SearchParameters(properties.getTopKShort(), properties.getMinScoreShort());
    }
    if (queryLength <= properties.getMediumQueryMaxLength()) {
      return new SearchParameters(properties.getTopKMedium(), properties.getMinScoreDefault());
    }
    return new SearchParameters(properties.getTopKLong(), properties.getMinScoreDefault());
  }

  public record SearchParameters(int topK, double minScore) {
  }
}
