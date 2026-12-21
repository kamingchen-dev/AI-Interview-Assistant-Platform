package interview.guide.modules.knowledgebase.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;

import java.util.List;
import java.util.regex.Pattern;

final class QuestionReadiness {
  private static final Pattern WEIGHT = Pattern.compile("([^:：；;\r\n]+)[:：]\\s*([1-9][0-9]{0,2})\\s*(?:分|points?|pts?)");

  private QuestionReadiness() {
  }

  static boolean hasMaterials(String question, String answer, List<String> points, String rubric) {
    return hasText(question) && hasText(answer) && hasText(rubric)
        && points != null && points.stream().anyMatch(QuestionReadiness::hasText);
  }

  static void requirePublishable(String label, String question, String answer,
                                List<String> points, String rubric) {
    if (!hasMaterials(question, answer, points, rubric)) {
      throw new BusinessException(ErrorCode.BAD_REQUEST,
          label + " requires a question, a reference answer, an assessment point, and a rubric.");
    }
    int total = 0;
    for (String part : rubric.strip().split("[；;\\n]")) {
      var match = WEIGHT.matcher(part.strip());
      if (!match.matches() || match.group(1).isBlank()) {
        throw invalidRubric(label);
      }
      total += Integer.parseInt(match.group(2));
      if (total > 100) {
        throw invalidRubric(label);
      }
    }
    if (total != 100) {
      throw invalidRubric(label);
    }
  }

  private static BusinessException invalidRubric(String label) {
    return new BusinessException(ErrorCode.BAD_REQUEST,
        label + " requires a rubric such as “Criteria one: 60 points; Criteria two: 40 points” that totals 100 points.");
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }
}
