package interview.guide.modules.interview.model;

import interview.guide.common.model.AsyncTaskStatus;
import interview.guide.modules.resume.model.ResumeEntity;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Interview Entity
 */
@Entity
@Table(name = "interview_sessions", indexes = {
    @Index(name = "idx_interview_session_resume_created", columnList = "resume_id,created_at"),
    @Index(name = "idx_interview_session_resume_status_created", columnList = "resume_id,status,created_at"),
    @Index(name = "idx_interview_session_skill_created", columnList = "skillId,createdAt")
})
public class InterviewSessionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Session ID (UUID)
    @Column(nullable = false, unique = true, length = 36)
    private String sessionId;

    // Create request strategizing (text-only interview to create links)
    @Column(name = "request_id", unique = true, length = 64)
    private String requestId;

    // Interview theme
    @Column(length = 64)
    private String skillId = "java-backend";

    // Difficulty level (junior / mid / senior)
    @Column(length = 16)
    private String difficulty = "mid";

    // CV ID (direct mapping of FK column to avoid LAZY loading triggering additional queries)
    @Column(name = "resume_id", insertable = false, updatable = false)
    private Long resumeId;

    // Associated curriculum vitae (optional, support for generic CV interviews)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resume_id")
    private ResumeEntity resume;

    // Total number of issues
    private Integer totalQuestions;

    // Index to Current Issues
    private Integer currentQuestionIndex = 0;

    // Session Status
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private SessionStatus status = SessionStatus.CREATED;

    // Question List (JSON format)
    @Column(columnDefinition = "TEXT")
    private String questionsJson;

    // Total score (0-100)
    private Integer overallScore;

    // Overall evaluation
    @Column(columnDefinition = "TEXT")
    private String overallFeedback;

    // Advantages (JSON)
    @Column(columnDefinition = "TEXT")
    private String strengthsJson;

    // Recommendations for improvement (JSON)
    @Column(columnDefinition = "TEXT")
    private String improvementsJson;

    // Reference to (JSON)
    @Column(columnDefinition = "TEXT")
    private String referenceAnswersJson;

    // Interviews with the record of answers
    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<InterviewAnswerEntity> answers = new ArrayList<>();

    // Created
    @Column(nullable = false)
    private LocalDateTime createdAt;

    // Completion
    private LocalDateTime completedAt;

    // Assessment of status (steed assessment)
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private AsyncTaskStatus evaluateStatus;

    // Assess bug information
    @Column(length = 500)
    private String evaluateError;

    // LLM Provider
    @Column(length = 50)
    private String llmProvider = "dashscope";

    // Session from: NORMAL / KNOWLEDGE_BASE
    @Column(length = 32)
    private String sourceType = "NORMAL";

    // Knowledge base interview source knowledge base ID
    private Long knowledgeBaseId;

    // Knowledge Base Interview Direction (from the Board, general interview is nud)
    @Column(length = 64)
    private String interviewCategory;

    public enum SessionStatus {
        CREATED,      // Session created
        IN_PROGRESS,  // Interviews are in progress.
        COMPLETED,    // Interview completed
        EVALUATED     // Assessment reports generated
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public Long getResumeId() {
        return resumeId;
    }

    public ResumeEntity getResume() {
        return resume;
    }

    public void setResume(ResumeEntity resume) {
        this.resume = resume;
    }

    public Integer getTotalQuestions() {
        return totalQuestions;
    }

    public void setTotalQuestions(Integer totalQuestions) {
        this.totalQuestions = totalQuestions;
    }

    public Integer getCurrentQuestionIndex() {
        return currentQuestionIndex;
    }

    public void setCurrentQuestionIndex(Integer currentQuestionIndex) {
        this.currentQuestionIndex = currentQuestionIndex;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public void setStatus(SessionStatus status) {
        this.status = status;
    }

    public String getQuestionsJson() {
        return questionsJson;
    }

    public void setQuestionsJson(String questionsJson) {
        this.questionsJson = questionsJson;
    }

    public Integer getOverallScore() {
        return overallScore;
    }

    public void setOverallScore(Integer overallScore) {
        this.overallScore = overallScore;
    }

    public String getOverallFeedback() {
        return overallFeedback;
    }

    public void setOverallFeedback(String overallFeedback) {
        this.overallFeedback = overallFeedback;
    }

    public String getStrengthsJson() {
        return strengthsJson;
    }

    public void setStrengthsJson(String strengthsJson) {
        this.strengthsJson = strengthsJson;
    }

    public String getImprovementsJson() {
        return improvementsJson;
    }

    public void setImprovementsJson(String improvementsJson) {
        this.improvementsJson = improvementsJson;
    }

    public String getReferenceAnswersJson() {
        return referenceAnswersJson;
    }

    public void setReferenceAnswersJson(String referenceAnswersJson) {
        this.referenceAnswersJson = referenceAnswersJson;
    }

    public List<InterviewAnswerEntity> getAnswers() {
        return answers;
    }

    public void setAnswers(List<InterviewAnswerEntity> answers) {
        this.answers = answers;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public AsyncTaskStatus getEvaluateStatus() {
        return evaluateStatus;
    }

    public void setEvaluateStatus(AsyncTaskStatus evaluateStatus) {
        this.evaluateStatus = evaluateStatus;
    }

    public String getEvaluateError() {
        return evaluateError;
    }

    public void setEvaluateError(String evaluateError) {
        this.evaluateError = evaluateError;
    }

    public String getLlmProvider() {
        return llmProvider;
    }

    public void setLlmProvider(String llmProvider) {
        this.llmProvider = llmProvider;
    }

    public String getSkillId() {
        return skillId;
    }

    public void setSkillId(String skillId) {
        this.skillId = skillId;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
    }

    public Long getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    public void setKnowledgeBaseId(Long knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    public String getInterviewCategory() {
        return interviewCategory;
    }

    public void setInterviewCategory(String interviewCategory) {
        this.interviewCategory = interviewCategory;
    }

    public void addAnswer(InterviewAnswerEntity answer) {
        answers.add(answer);
        answer.setSession(this);
    }
}
