package interview.guide.modules.interview.model;

import java.util.List;

/**
 * Interview session DTO
 */
public record InterviewSessionDTO(
    String sessionId,
    String resumeText,
    int totalQuestions,
    int currentQuestionIndex,
    List<InterviewQuestionDTO> questions,
    SessionStatus status,
    Long knowledgeBaseId,
    String interviewCategory
) {
    public enum SessionStatus {
        CREATED,      // Session created
        IN_PROGRESS,  // Interviews are in progress.
        COMPLETED,    // Interview completed
        EVALUATED     // Assessment reports generated
    }
}
