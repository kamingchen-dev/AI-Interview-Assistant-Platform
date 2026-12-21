package interview.guide.modules.resume.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Results of curriculum vitae evaluation
 * Resume Analysis Entity
 */
@Entity
@Table(name = "resume_analyses")
public class ResumeAnalysisEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Associated curriculum vitae
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resume_id", nullable = false)
    private ResumeEntity resume;

    // Total score (0-100)
    private Integer overallScore;

    // Ratings per dimension
    private Integer contentScore;      // Content integrity (0-25)
    private Integer structureScore;    // Structure clarity (0-20)
    private Integer skillMatchScore;   // Skills Match (0-25)
    private Integer expressionScore;   // Expression of professionalism (0-15)
    private Integer projectScore;      // Project experience (0-15)

    // Summary of curricula vitae
    @Column(columnDefinition = "TEXT")
    private String summary;

    // Accomplishment List (JSON format)
    @Column(columnDefinition = "TEXT")
    private String strengthsJson;

    // Recommended List for Improvement (JSON format)
    @Column(columnDefinition = "TEXT")
    private String suggestionsJson;

    // Evaluation time
    @Column(nullable = false)
    private LocalDateTime analyzedAt;

    @PrePersist
    protected void onCreate() {
        analyzedAt = LocalDateTime.now();
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public ResumeEntity getResume() {
        return resume;
    }

    public void setResume(ResumeEntity resume) {
        this.resume = resume;
    }

    public Integer getOverallScore() {
        return overallScore;
    }

    public void setOverallScore(Integer overallScore) {
        this.overallScore = overallScore;
    }

    public Integer getContentScore() {
        return contentScore;
    }

    public void setContentScore(Integer contentScore) {
        this.contentScore = contentScore;
    }

    public Integer getStructureScore() {
        return structureScore;
    }

    public void setStructureScore(Integer structureScore) {
        this.structureScore = structureScore;
    }

    public Integer getSkillMatchScore() {
        return skillMatchScore;
    }

    public void setSkillMatchScore(Integer skillMatchScore) {
        this.skillMatchScore = skillMatchScore;
    }

    public Integer getExpressionScore() {
        return expressionScore;
    }

    public void setExpressionScore(Integer expressionScore) {
        this.expressionScore = expressionScore;
    }

    public Integer getProjectScore() {
        return projectScore;
    }

    public void setProjectScore(Integer projectScore) {
        this.projectScore = projectScore;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getStrengthsJson() {
        return strengthsJson;
    }

    public void setStrengthsJson(String strengthsJson) {
        this.strengthsJson = strengthsJson;
    }

    public String getSuggestionsJson() {
        return suggestionsJson;
    }

    public void setSuggestionsJson(String suggestionsJson) {
        this.suggestionsJson = suggestionsJson;
    }

    public LocalDateTime getAnalyzedAt() {
        return analyzedAt;
    }

    public void setAnalyzedAt(LocalDateTime analyzedAt) {
        this.analyzedAt = analyzedAt;
    }
}
