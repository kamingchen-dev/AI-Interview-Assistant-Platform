package interview.guide.common.evaluation;

/**
 * General interview question-and-answer records (shared text and voice interviews)
 * QuestionIndex and parentQuetionIndex are 0-baseed with 1 added for presentation
 */
public record QaRecord(
    int questionIndex,
    String question,
    String category,
    String userAnswer,   // null means no answer.
    boolean followUp,
    Integer parentQuestionIndex
) {
  public QaRecord(int questionIndex, String question, String category, String userAnswer) {
    this(questionIndex, question, category, userAnswer, false, null);
  }

  /**
   * Check the index of the main questions of which they belong; do not ask to return to the index of their own
   */
  public int groupRootIndex() {
    return followUp && parentQuestionIndex != null ? parentQuestionIndex : questionIndex;
  }
}
