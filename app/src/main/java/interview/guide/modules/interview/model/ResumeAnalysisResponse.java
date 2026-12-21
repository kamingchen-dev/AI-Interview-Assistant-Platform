package interview.guide.modules.interview.model;

import java.util.List;

/**
 * DTO response to curriculum vitae analysis
 */
public record ResumeAnalysisResponse(
    // Total score (0-100)
    int overallScore,

    // Ratings per dimension
    ScoreDetail scoreDetail,

    // Summary of curricula vitae
    String summary,

    // A list of advantages
    List<String> strengths,

    // List of recommendations for improvement
    List<Suggestion> suggestions,

    // Original curriculum vitae
    String originalText
) {

    /**
     * Details of the ratings by dimension
     */
    public record ScoreDetail(
        int contentScore,       // Content integrity (0-25)
        int structureScore,     // Structure clarity (0-20)
        int skillMatchScore,    // Skills Match (0-25)
        int expressionScore,    // Expression of professionalism (0-15)
        int projectScore        // Project experience (0-15)
    ) {}

    /**
     * Suggestions
     */
    public record Suggestion(
        String category,        // Category of recommendations: content, format, skills, projects, etc.
        String priority,        // Priority: High, medium, low
        String issue,           // Problem description
        String recommendation   // Specific recommendations
    ) {}
}
