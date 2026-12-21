package interview.guide.modules.knowledgebase.model;

import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;

import java.time.LocalDateTime;

/**
 * Knowledge base entity
 */
@Entity
@DynamicUpdate
@Table(name = "knowledge_bases", indexes = {
    @Index(name = "idx_kb_hash", columnList = "fileHash", unique = true),
    @Index(name = "idx_kb_category", columnList = "category")
})
public class KnowledgeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The SHA-256 HS for the file contents, for de-heavy
    @Column(nullable = false, unique = true, length = 64)
    private String fileHash;

    // Knowledge bank name (user custom or extraction from filename)
    @Column(nullable = false)
    private String name;

    // Classification/grouping (e.g. Java Interview, Project Files, etc.)
    @Column(length = 100)
    private String category;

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

    // Upload Time
    @Column(nullable = false)
    private LocalDateTime uploadedAt;

    // Last visit time
    private LocalDateTime lastAccessedAt;

    // Number of visits
    private Integer accessCount = 0;

    // Number of questions (number of questions from users about this knowledge base)
    private Integer questionCount = 0;

    // Quantified status (new upload with PENDING, as COMPLETED after a step-by-step process)
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private VectorStatus vectorStatus = VectorStatus.PENDING;

    // Quantified error information (record on failure)
    @Column(length = 500)
    private String vectorError;

    // Number of vector blocks
    private Integer chunkCount = 0;

    /**
     * This time, the Quantified Chuck Policy snapshot (no key JSON); null represents the old version default 800.
     */
    @Column(name = "vector_config")
    private String vectorConfig;

    /**
     * The last time for completion was quantified.
     */
    @Column(name = "vectorized_at")
    private LocalDateTime vectorizedAt;

    /**
     * The last effective progress time (state change and heartbeat move) is used to hold the task back to determination.
     */
    @Column(name = "vector_updated_at")
    private LocalDateTime vectorUpdatedAt;

    /**
     * Restores the number of automatic supplemental drops by the scheduler (move-re-test zero), independent of Stream retryCount.
     */
    @Column(name = "vector_recovery_count", nullable = false)
    private int vectorRecoveryCount = 0;

    /**
     * Current PROCESSING executes the intergenerational value; the condition heartbeat and the terminal writing must match the value.
     */
    @Column(name = "vector_attempt_id", length = 36)
    private String vectorAttemptId;

    // Problem Generation State
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private QuestionGenStatus questionGenStatus = QuestionGenStatus.NONE;

    // Problem generating error information (record on failure)
    @Column(length = 500)
    private String questionGenError;

    // Problem generation task ID (for stylistic judgements, to prevent old tasks from covering new tasks)
    @Column(length = 36)
    private String questionGenTaskId;

    @Column(name = "question_gen_attempt_id", length = 36)
    private String questionGenAttemptId;

    @Column(name = "question_gen_retry_count", nullable = false)
    private int questionGenRetryCount;

    // Problem generation parameter snapshot (does not contain Prompt, context or key)
    @Column(columnDefinition = "TEXT")
    private String questionGenConfig;

    // Summary of the outcome of problem generation
    @Column(length = 500)
    private String questionGenMessage;

    private Integer questionGenSavedCount = 0;

    private Integer questionGenSkippedCount = 0;

    private LocalDateTime questionGenUpdatedAt;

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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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

    public Integer getQuestionCount() {
        return questionCount;
    }

    public void setQuestionCount(Integer questionCount) {
        this.questionCount = questionCount;
    }

    public void incrementAccessCount() {
        this.accessCount++;
        this.lastAccessedAt = LocalDateTime.now();
    }

    public void incrementQuestionCount() {
        this.questionCount++;
        this.lastAccessedAt = LocalDateTime.now();
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public VectorStatus getVectorStatus() {
        return vectorStatus;
    }

    public void setVectorStatus(VectorStatus vectorStatus) {
        this.vectorStatus = vectorStatus;
    }

    public String getVectorError() {
        return vectorError;
    }

    public void setVectorError(String vectorError) {
        this.vectorError = vectorError;
    }

    public Integer getChunkCount() {
        return chunkCount;
    }

    public void setChunkCount(Integer chunkCount) {
        this.chunkCount = chunkCount;
    }

    public String getVectorConfig() {
        return vectorConfig;
    }

    public void setVectorConfig(String vectorConfig) {
        this.vectorConfig = vectorConfig;
    }

    public LocalDateTime getVectorizedAt() {
        return vectorizedAt;
    }

    public LocalDateTime getVectorUpdatedAt() {
        return vectorUpdatedAt;
    }

    public void setVectorUpdatedAt(LocalDateTime vectorUpdatedAt) {
        this.vectorUpdatedAt = vectorUpdatedAt;
    }

    public int getVectorRecoveryCount() {
        return vectorRecoveryCount;
    }

    public void setVectorRecoveryCount(int vectorRecoveryCount) {
        this.vectorRecoveryCount = vectorRecoveryCount;
    }

    public String getVectorAttemptId() {
        return vectorAttemptId;
    }

    public void setVectorAttemptId(String vectorAttemptId) {
        this.vectorAttemptId = vectorAttemptId;
    }

    public void setVectorizedAt(LocalDateTime vectorizedAt) {
        this.vectorizedAt = vectorizedAt;
    }

    public QuestionGenStatus getQuestionGenStatus() {
        return questionGenStatus;
    }

    public void setQuestionGenStatus(QuestionGenStatus questionGenStatus) {
        this.questionGenStatus = questionGenStatus;
    }

    public String getQuestionGenError() {
        return questionGenError;
    }

    public void setQuestionGenError(String questionGenError) {
        this.questionGenError = questionGenError;
    }

    public String getQuestionGenAttemptId() {
        return questionGenAttemptId;
    }

    public void setQuestionGenAttemptId(String attemptId) {
        this.questionGenAttemptId = attemptId;
    }

    public int getQuestionGenRetryCount() {
        return questionGenRetryCount;
    }

    public void setQuestionGenRetryCount(int retryCount) {
        this.questionGenRetryCount = retryCount;
    }

    public String getQuestionGenTaskId() {
        return questionGenTaskId;
    }

    public void setQuestionGenTaskId(String questionGenTaskId) {
        this.questionGenTaskId = questionGenTaskId;
    }

    public String getQuestionGenConfig() {
        return questionGenConfig;
    }

    public void setQuestionGenConfig(String questionGenConfig) {
        this.questionGenConfig = questionGenConfig;
    }

    public String getQuestionGenMessage() {
        return questionGenMessage;
    }

    public void setQuestionGenMessage(String questionGenMessage) {
        this.questionGenMessage = questionGenMessage;
    }

    public Integer getQuestionGenSavedCount() {
        return questionGenSavedCount;
    }

    public void setQuestionGenSavedCount(Integer questionGenSavedCount) {
        this.questionGenSavedCount = questionGenSavedCount;
    }

    public Integer getQuestionGenSkippedCount() {
        return questionGenSkippedCount;
    }

    public void setQuestionGenSkippedCount(Integer questionGenSkippedCount) {
        this.questionGenSkippedCount = questionGenSkippedCount;
    }

    public LocalDateTime getQuestionGenUpdatedAt() {
        return questionGenUpdatedAt;
    }

    public void setQuestionGenUpdatedAt(LocalDateTime questionGenUpdatedAt) {
        this.questionGenUpdatedAt = questionGenUpdatedAt;
    }
}
