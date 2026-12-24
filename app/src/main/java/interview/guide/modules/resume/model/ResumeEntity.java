package interview.guide.modules.resume.model;

import interview.guide.common.model.AsyncTaskStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Curricula vitae
 * Resume Entity for deduplication and persistence
 */
@Entity
@Table(name = "resumes", indexes = {
    @Index(name = "idx_resume_hash", columnList = "fileHash", unique = true)
})
public class ResumeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The SHA-256 HS for the file contents, for de-heavy
    @Column(nullable = false, unique = true, length = 64)
    private String fileHash;

    // Original filename
    @Column(nullable = false)
    private String originalFilename;

    // File Size (bytes)
    private Long fileSize;

    // File type
    private String contentType;

    // RustFS stored files Key
    @Column(length = 500)
    private String storageKey;

    // RustFS stored file URL
    @Column(length = 1000)
    private String storageUrl;

    // The text of the curriculum vitae is parsed
    @Column(columnDefinition = "TEXT")
    private String resumeText;

    // Upload Time
    @Column(nullable = false)
    private LocalDateTime uploadedAt;

    // Last visit time
    private LocalDateTime lastAccessedAt;

    // Number of visits
    private Integer accessCount = 0;

    // Analyze state (new upload with PENDING, as COMPLETED after an asymptomatic analysis is completed)
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private AsyncTaskStatus analyzeStatus = AsyncTaskStatus.PENDING;

    /**
     * The last effective progress time (state change and heartbeat move) is used to hold the task back to determination.
     */
    @jakarta.persistence.Column(name = "analyze_updated_at")
    private java.time.LocalDateTime analyzeUpdatedAt;

    /**
     * Restores the number of automatic supplemental drops by the scheduler (move-re-test zero), independent of Stream retryCount.
     */
    @jakarta.persistence.Column(name = "analyze_recovery_count", nullable = false)
    private int analyzeRecoveryCount = 0;

    /**
     * Current PROCESSING executes the intergenerational value; the condition heartbeat and the terminal writing must match the value.
     */
    @Column(name = "analyze_attempt_id", length = 36)
    private String analyzeAttemptId;

    // Analyse error information (record on failure)
    @Column(length = 500)
    private String analyzeError;

    @PrePersist
    protected void onCreate() {
        uploadedAt = LocalDateTime.now();
        lastAccessedAt = LocalDateTime.now();
        accessCount = 1;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFileHash() {
        return fileHash;
    }

    public void setFileHash(String fileHash) {
        this.fileHash = fileHash;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public void setFileSize(Long fileSize) {
        this.fileSize = fileSize;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public void setStorageKey(String storageKey) {
        this.storageKey = storageKey;
    }

    public String getStorageUrl() {
        return storageUrl;
    }

    public void setStorageUrl(String storageUrl) {
        this.storageUrl = storageUrl;
    }

    public String getResumeText() {
        return resumeText;
    }

    public void setResumeText(String resumeText) {
        this.resumeText = resumeText;
    }

    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(LocalDateTime uploadedAt) {
        this.uploadedAt = uploadedAt;
    }

    public LocalDateTime getLastAccessedAt() {
        return lastAccessedAt;
    }

    public void setLastAccessedAt(LocalDateTime lastAccessedAt) {
        this.lastAccessedAt = lastAccessedAt;
    }

    public Integer getAccessCount() {
        return accessCount;
    }

    public void setAccessCount(Integer accessCount) {
        this.accessCount = accessCount;
    }

    public void incrementAccessCount() {
        this.accessCount = (this.accessCount == null ? 0 : this.accessCount) + 1;
        this.lastAccessedAt = LocalDateTime.now();
    }

    public AsyncTaskStatus getAnalyzeStatus() {
        return analyzeStatus;
    }

    public java.time.LocalDateTime getAnalyzeUpdatedAt() {
        return analyzeUpdatedAt;
    }

    public void setAnalyzeUpdatedAt(java.time.LocalDateTime analyzeUpdatedAt) {
        this.analyzeUpdatedAt = analyzeUpdatedAt;
    }

    public int getAnalyzeRecoveryCount() {
        return analyzeRecoveryCount;
    }

    public void setAnalyzeRecoveryCount(int analyzeRecoveryCount) {
        this.analyzeRecoveryCount = analyzeRecoveryCount;
    }

    public String getAnalyzeAttemptId() {
        return analyzeAttemptId;
    }

    public void setAnalyzeAttemptId(String analyzeAttemptId) {
        this.analyzeAttemptId = analyzeAttemptId;
    }

    public void setAnalyzeStatus(AsyncTaskStatus analyzeStatus) {
        this.analyzeStatus = analyzeStatus;
    }

    public String getAnalyzeError() {
        return analyzeError;
    }

    public void setAnalyzeError(String analyzeError) {
        this.analyzeError = analyzeError;
    }
}
