package interview.guide.modules.resume.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.model.AsyncTaskStatus;
import interview.guide.infrastructure.mapper.ResumeMapper;
import interview.guide.modules.interview.model.ResumeAnalysisResponse;
import interview.guide.modules.interview.service.InterviewPersistenceService;
import interview.guide.modules.resume.model.ResumeAnalysisEntity;
import interview.guide.modules.resume.model.ResumeEntity;
import interview.guide.modules.resume.repository.ResumeAnalysisRepository;
import interview.guide.modules.resume.repository.ResumeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Permanentization of curriculum vitae
 * Persistence of curriculum vitae and evaluation results, with all correlation data removed when curriculum vitae is deleted
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResumePersistenceService {

    private final ResumeRepository resumeRepository;
    private final ResumeAnalysisRepository analysisRepository;
    private final ObjectMapper objectMapper;
    private final ResumeMapper resumeMapper;
    private final InterviewPersistenceService interviewPersistenceService;

    /**
     * Record a duplicate upload while locking the same row the analysis worker updates.
     */
    @Transactional
    public Optional<ResumeEntity> recordDuplicateUpload(String fileHash) {
        Optional<ResumeEntity> existing = resumeRepository.findByFileHashForUpdate(fileHash);
        existing.ifPresent(ResumeEntity::incrementAccessCount);
        return existing;
    }

    /**
     * Save new curriculum vitae
     */
    @Transactional(rollbackFor = Exception.class)
    public ResumeEntity saveResume(MultipartFile file, String fileHash, String resumeText,
                                   String storageKey, String storageUrl) {
        try {
            ResumeEntity resume = new ResumeEntity();
            resume.setFileHash(fileHash);
            resume.setOriginalFilename(file.getOriginalFilename());
            resume.setFileSize(file.getSize());
            resume.setContentType(file.getContentType());
            resume.setStorageKey(storageKey);
            resume.setStorageUrl(storageUrl);
            resume.setResumeText(resumeText);
            // Initialization of progress time: NULL will be excluded from the threshold of stale scan
            resume.setAnalyzeUpdatedAt(java.time.LocalDateTime.now());

            ResumeEntity saved = resumeRepository.save(resume);
            log.info("Curricula vitae saved: id={}, hash={}", saved.getId(), fileHash);

            return saved;
        } catch (DataIntegrityViolationException e) {
            // The upload service can look up a concurrent insert after this transaction rolls back.
            throw e;
        } catch (Exception e) {
            log.error("Failed to save curriculum vitae: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.RESUME_UPLOAD_FAILED, "Failed to save resume.", e);
        }
    }

    @Transactional
    public void restoreTextIfAnalysisOwned(Long resumeId, String attemptId, String resumeText) {
        if (resumeRepository.restoreTextIfAnalysisOwned(resumeId, attemptId, resumeText) != 1) {
            throw new BusinessException(ErrorCode.RESUME_ANALYSIS_FAILED, "The analysis attempt is no longer active.");
        }
    }

    @Transactional
    public void resetAnalysisForRetry(Long resumeId) {
        if (resumeRepository.resetAnalysisForRetry(resumeId, LocalDateTime.now()) != 1) {
            throw new BusinessException(ErrorCode.RESUME_NOT_FOUND);
        }
    }

    /**
     * Keep the results of the CV evaluation
     */
    @Transactional(rollbackFor = Exception.class)
    public ResumeAnalysisEntity saveAnalysis(ResumeEntity resume, ResumeAnalysisResponse analysis) {
        return saveAnalysisInternal(resume, analysis);
    }

    private ResumeAnalysisEntity saveAnalysisInternal(ResumeEntity resume,
                                                       ResumeAnalysisResponse analysis) {
        try {
            // Use MapStruct map base field
            ResumeAnalysisEntity entity = resumeMapper.toAnalysisEntity(analysis);
            entity.setResume(resume);

            // JSON field needs to be manually sequenced
            entity.setStrengthsJson(objectMapper.writeValueAsString(analysis.strengths()));
            entity.setSuggestionsJson(objectMapper.writeValueAsString(analysis.suggestions()));

            ResumeAnalysisEntity saved = analysisRepository.save(entity);
            log.info("The results of the CV evaluation are saved: analysisID={}, resumeId={}, score={}",
                    saved.getId(), resume.getId(), analysis.overallScore());

            return saved;
        } catch (JacksonException e) {
            log.error("The serial evaluation failed: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.RESUME_ANALYSIS_FAILED, "Failed to save evaluation results");
        }
    }

    /** Commit a report and its completed status together while the attempt still owns the row. */
    @Transactional(rollbackFor = Exception.class)
    public ResumeAnalysisEntity saveAnalysisIfOwned(Long resumeId, String attemptId,
                                                     ResumeAnalysisResponse analysis) {
        ResumeEntity resume = resumeRepository.findByIdForUpdate(resumeId)
            .orElseThrow(() -> new BusinessException(ErrorCode.RESUME_NOT_FOUND));
        if (resume.getAnalyzeStatus() != AsyncTaskStatus.PROCESSING
            || !Objects.equals(resume.getAnalyzeAttemptId(), attemptId)) {
            throw new BusinessException(ErrorCode.RESUME_ANALYSIS_FAILED,
                "The analysis attempt is no longer active.");
        }
        resume.setAnalyzeStatus(AsyncTaskStatus.COMPLETED);
        resume.setAnalyzeError(null);
        resume.setAnalyzeAttemptId(null);
        resume.setAnalyzeUpdatedAt(LocalDateTime.now());
        return saveAnalysisInternal(resume, analysis);
    }

    /**
     * Access to the latest evaluation of curriculum vitae
     */
    public Optional<ResumeAnalysisEntity> getLatestAnalysis(Long resumeId) {
        return Optional.ofNullable(analysisRepository.findFirstByResumeIdOrderByAnalyzedAtDesc(resumeId));
    }

    /**
     * Access to updated evaluation results of curriculum vitae (returned to DTO)
     */
    @Transactional(readOnly = true)
    public Optional<ResumeAnalysisResponse> getLatestAnalysisAsDTO(Long resumeId) {
        return getLatestAnalysis(resumeId).map(this::entityToDTO);
    }

    /**
     * Get all resumes
     */
    public List<ResumeEntity> findAllResumes() {
        return resumeRepository.findAll();
    }

    /**
     * Get all the evaluation records of the resume.
     */
    public List<ResumeAnalysisEntity> findAnalysesByResumeId(Long resumeId) {
        return analysisRepository.findByResumeIdOrderByAnalyzedAtDesc(resumeId);
    }

    /**
     * Convert entity to DTO
     */
    public ResumeAnalysisResponse entityToDTO(ResumeAnalysisEntity entity) {
        try {
            List<String> strengths = objectMapper.readValue(
                entity.getStrengthsJson() != null ? entity.getStrengthsJson() : "[]",
                    new TypeReference<>() {
                    }
            );

            List<ResumeAnalysisResponse.Suggestion> suggestions = objectMapper.readValue(
                entity.getSuggestionsJson() != null ? entity.getSuggestionsJson() : "[]",
                    new TypeReference<>() {
                    }
            );

            return new ResumeAnalysisResponse(
                entity.getOverallScore(),
                resumeMapper.toScoreDetail(entity),  // Automap using MapStruct
                entity.getSummary(),
                strengths,
                suggestions,
                entity.getResume().getResumeText()
            );
        } catch (JacksonException e) {
            log.error("The counter-sequencing evaluation failed: {}", e.getMessage());
            throw new BusinessException(ErrorCode.RESUME_ANALYSIS_FAILED, "Failed to get evaluation results");
        }
    }

    /**
     * Resumed on ID
     */
    public Optional<ResumeEntity> findById(Long id) {
        return resumeRepository.findById(id);
    }

    /** Delete the resume and dependent records together, returning the key for post-commit cleanup. */
    @Transactional(rollbackFor = Exception.class)
    public String deleteResume(Long id) {
        ResumeEntity resume = resumeRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new BusinessException(ErrorCode.RESUME_NOT_FOUND));

        interviewPersistenceService.deleteSessionsByResumeId(id);
        List<ResumeAnalysisEntity> analyses = analysisRepository.findByResumeIdOrderByAnalyzedAtDesc(id);
        if (!analyses.isEmpty()) {
            analysisRepository.deleteAll(analyses);
        }

        resumeRepository.delete(resume);
        return resume.getStorageKey();
    }
}
