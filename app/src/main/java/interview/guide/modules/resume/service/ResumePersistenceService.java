package interview.guide.modules.resume.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.infrastructure.file.FileHashService;
import interview.guide.infrastructure.mapper.ResumeMapper;
import interview.guide.modules.interview.model.ResumeAnalysisResponse;
import interview.guide.modules.resume.model.ResumeAnalysisEntity;
import interview.guide.modules.resume.model.ResumeEntity;
import interview.guide.modules.resume.repository.ResumeAnalysisRepository;
import interview.guide.modules.resume.repository.ResumeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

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
    private final FileHashService fileHashService;

    /**
     * Check if curriculum vitae exist (based on the content of the document: ash)
     *
     * @param file Upload File
     * @return If there is a return to an existing CV entity, then return empty
     */
    public Optional<ResumeEntity> findExistingResume(MultipartFile file) {
        try {
            String fileHash = fileHashService.calculateHash(file);
            Optional<ResumeEntity> existing = resumeRepository.findByFileHash(fileHash);

            if (existing.isPresent()) {
                log.info("Repeated CV detected: hash={}", fileHash);
                ResumeEntity resume = existing.get();
                resume.incrementAccessCount();
                resumeRepository.save(resume);
            }

            return existing;
        } catch (Exception e) {
            log.error("Error checking resumes: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Save new curriculum vitae
     */
    @Transactional(rollbackFor = Exception.class)
    public ResumeEntity saveResume(MultipartFile file, String resumeText,
                                   String storageKey, String storageUrl) {
        try {
            String fileHash = fileHashService.calculateHash(file);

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
        } catch (Exception e) {
            log.error("Failed to save curriculum vitae: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.RESUME_UPLOAD_FAILED, "Failed to save curriculum vitae");
        }
    }

    /**
     * Reload the body of the resume (independent short matter for use by Streat consumer from RustFS restoration)
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateResumeText(Long resumeId, String resumeText) {
        ResumeEntity resume = resumeRepository.findById(resumeId)
            .orElseThrow(() -> new BusinessException(ErrorCode.RESUME_NOT_FOUND, "There's no resume."));
        resume.setResumeText(resumeText);
        resumeRepository.save(resume);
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

    /**
     * Lock the CV row and verify the current execution generations to save analysis to prevent older consumers from being stored after time-consuming recovery.
     */
    @Transactional(rollbackFor = Exception.class)
    public ResumeAnalysisEntity saveAnalysisIfOwned(Long resumeId, String attemptId,
                                                     ResumeAnalysisResponse analysis) {
        ResumeEntity resume = resumeRepository.findByIdForUpdate(resumeId)
            .orElseThrow(() -> new BusinessException(ErrorCode.RESUME_NOT_FOUND, "There's no resume."));
        if (resume.getAnalyzeStatus() != interview.guide.common.model.AsyncTaskStatus.PROCESSING
            || !Objects.equals(resume.getAnalyzeAttemptId(), attemptId)) {
            throw new BusinessException(ErrorCode.RESUME_ANALYSIS_FAILED, "The power to analyse mission performance has lapsed");
        }
        resume.setAnalyzeUpdatedAt(java.time.LocalDateTime.now());
        resumeRepository.save(resume);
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

    /**
     * Delete curriculum vitae and all associated data
     * Includes: curriculum vitae analysis records, interview session (with automatic deletion of interview answers)
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteResume(Long id) {
        Optional<ResumeEntity> resumeOpt = resumeRepository.findById(id);
        if (resumeOpt.isEmpty()) {
            throw new BusinessException(ErrorCode.RESUME_NOT_FOUND);
        }

        ResumeEntity resume = resumeOpt.get();

        // 1. Delete all resume analysis records
        List<ResumeAnalysisEntity> analyses = analysisRepository.findByResumeIdOrderByAnalyzedAtDesc(id);
        if (!analyses.isEmpty()) {
            analysisRepository.deleteAll(analyses);
            log.info("Deleted {} Record of analysis of résumés", analyses.size());
        }

        // 2. Delete CV entity (interview session will be deleted on service level)
        resumeRepository.delete(resume);
        log.info("Curricula vitae deleted: id={}, filename={}", id, resume.getOriginalFilename());
    }
}
