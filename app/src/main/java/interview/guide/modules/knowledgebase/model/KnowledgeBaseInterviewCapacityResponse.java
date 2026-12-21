package interview.guide.modules.knowledgebase.model;

import java.util.List;

/**
 * The knowledge base interviews are available at the capacity of the number of designated directions, difficulties and main questions.
 */
public record KnowledgeBaseInterviewCapacityResponse(
    Long knowledgeBaseId,
    String category,
    String difficulty,
    int mainQuestionCount,
    List<CategoryOption> categories,
    List<FollowUpOption> followUpOptions
) {

  public record CategoryOption(
      String category,
      int availableQuestionCount
  ) {
  }

  public record FollowUpOption(
      int followUpCount,
      int availableQuestionCount,
      boolean selectable
  ) {
  }
}
