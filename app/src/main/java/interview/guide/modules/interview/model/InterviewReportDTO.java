package interview.guide.modules.interview.model;

import java.util.List;

/**
 * Interview evaluation report
 */
public record InterviewReportDTO(
    String sessionId,
    int totalQuestions,
    int overallScore,                          // Total score (0-100)
    List<CategoryScore> categoryScores,        // Scores by category
    List<QuestionEvaluation> questionDetails,  // Details of each question
    String overallFeedback,                    // Overall evaluation
    List<String> strengths,                    // Strengths
    List<String> improvements,                 // Suggestions
    List<ReferenceAnswer> referenceAnswers     // Reference to the answer
) {
    /**
     * Category score
     */
    public record CategoryScore(
        String category,
        int score,
        int questionCount
    ) {}

    /**
     * Details of the problem assessment
     */
    public record QuestionEvaluation(
        int questionIndex,
        String question,
        String category,
        String userAnswer,
        int score,
        String feedback
    ) {}

    /**
     * Reference to the answer
     */
    public record ReferenceAnswer(
        int questionIndex,
        String question,
        String referenceAnswer,
        List<String> keyPoints
    ) {}
}
