package interview.guide.modules.resume.model;

import java.util.List;

public record ResumeAnalysisResponse(
    int overallScore,
    ScoreDetail scoreDetail,
    String summary,
    List<String> strengths,
    List<Suggestion> suggestions,
    String originalText
) {

  public record ScoreDetail(
      int contentScore,
      int structureScore,
      int skillMatchScore,
      int expressionScore,
      int projectScore
  ) {
  }

  public record Suggestion(
      String category,
      String priority,
      String issue,
      String recommendation
  ) {
  }
}
