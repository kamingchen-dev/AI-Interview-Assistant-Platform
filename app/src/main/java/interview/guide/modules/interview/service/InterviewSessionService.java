package interview.guide.modules.interview.service;

import interview.guide.common.constant.CommonConstants.InterviewDefaults;
import interview.guide.common.ai.LlmProviderRegistry;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.model.AsyncTaskStatus;
import interview.guide.infrastructure.redis.InterviewSessionCache;
import interview.guide.infrastructure.redis.InterviewSessionCache.CachedSession;
import interview.guide.infrastructure.redis.RedisService;
import interview.guide.infrastructure.redis.RedisService.LockedOperation;
import interview.guide.modules.interview.listener.EvaluateStreamProducer;
import interview.guide.modules.interview.model.CreateInterviewRequest;
import interview.guide.modules.interview.model.HistoricalQuestion;
import interview.guide.modules.interview.model.InterviewAnswerEntity;
import interview.guide.modules.interview.model.InterviewQuestionDTO;
import interview.guide.modules.interview.model.InterviewReportDTO;
import interview.guide.modules.interview.model.InterviewSessionDTO;
import interview.guide.modules.interview.model.InterviewSessionEntity;
import interview.guide.modules.interview.model.SubmitAnswerRequest;
import interview.guide.modules.interview.model.SubmitAnswerResponse;
import interview.guide.modules.interview.model.InterviewSessionDTO.SessionStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Interview session management services
 * Manage interview session life cycle, use Redis cache session status
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewSessionService {

    private static final String CREATE_LOCK_PREFIX = "interview:create:";
    private static final String CREATE_RESULT_PREFIX = "interview:create:result:";
    private static final Duration CREATE_RESULT_TTL = Duration.ofDays(1);

    private final InterviewQuestionService questionService;
    private final AnswerEvaluationService evaluationService;
    private final InterviewPersistenceService persistenceService;
    private final InterviewSessionCache sessionCache;
    private final ObjectMapper objectMapper;
    private final EvaluateStreamProducer evaluateStreamProducer;
    private final LlmProviderRegistry llmProviderRegistry;
    private final RedisService redisService;

    /**
     * Create a new interview session
     * Note: If there is an unfinished session, no new session will be created, but instead return to the existing session
     * Frontend should call for a findUnfinishedSsession check or force creation using the forceCreate parameter
     */
    public InterviewSessionDTO createSession(CreateInterviewRequest request) {
        String requestId = normalizeRequestId(request.requestId());
        if (requestId == null) {
            return createSessionInternal(request);
        }

        return redisService.executeWithLock(
            CREATE_LOCK_PREFIX + requestId,
            185,
            600,
            TimeUnit.SECONDS,
            () -> createIdempotentSession(request, requestId)
        );
    }

    private InterviewSessionDTO createIdempotentSession(CreateInterviewRequest request, String requestId) {
        String resultKey = CREATE_RESULT_PREFIX + requestId;
        String cachedSessionId = redisService.get(resultKey);
        if (cachedSessionId != null) {
            log.info("Create request to repeat the cache: requestId={}, sessionId={}", requestId, cachedSessionId);
            return getSession(cachedSessionId);
        }

        Optional<InterviewSessionEntity> existing = persistenceService.findByRequestId(requestId);
        if (existing.isPresent()) {
            String existingSessionId = existing.get().getSessionId();
            log.info("Create request from database restoration etc: requestID={}, sessionId={}",
                requestId, existingSessionId);
            redisService.set(resultKey, existingSessionId, CREATE_RESULT_TTL);
            return getSession(existingSessionId);
        }

        InterviewSessionDTO created = createSessionInternal(request, requestId);
        redisService.set(resultKey, created.sessionId(), CREATE_RESULT_TTL);
        return created;
    }

    private InterviewSessionDTO createSessionInternal(CreateInterviewRequest request) {
        return createSessionInternal(request, null);
    }

    private InterviewSessionDTO createSessionInternal(CreateInterviewRequest request, String requestId) {
        // Check if there is an incomplete session if resumeId is specified and not created
        if (request.resumeId() != null && !Boolean.TRUE.equals(request.forceCreate())) {
            Optional<InterviewSessionDTO> unfinishedOpt = findUnfinishedSession(request.resumeId());
            if (unfinishedOpt.isPresent()) {
                log.info("Unfinished interview session detected, returned to existing session: resumeId={}, sessionId={}",
                    request.resumeId(), unfinishedOpt.get().sessionId());
                return unfinishedOpt.get();
            }
        }

        String sessionId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String skillId = request.skillId() != null ? request.skillId() : InterviewDefaults.SKILL_ID;
        String difficulty = request.difficulty() != null ? request.difficulty() : InterviewDefaults.DIFFICULTY;

        log.info("_Other Organiser: {}, skill: {}, difficulty: {}, questionCount: {}, resumeId: {}",
            sessionId, skillId, difficulty, request.questionCount(), request.resumeId());

        // Get history questions (general mode check with skillId, profile match with rumeId + skillId)
        List<HistoricalQuestion> historicalQuestions =
            persistenceService.getHistoricalQuestions(skillId, request.resumeId());

        // Based on Skill generating interview issues
        List<InterviewQuestionDTO> questions = questionService.generateQuestionsBySkill(
            request.llmProvider(),
            skillId,
            difficulty,
            request.resumeText(),
            request.questionCount(),
            historicalQuestions,
            request.customCategories(),
            request.jdText()
        );

        if (requestId != null) {
            try {
                persistenceService.saveIdempotentSession(
                    sessionId,
                    request.resumeId(),
                    questions.size(),
                    questions,
                    request.llmProvider(),
                    skillId,
                    difficulty,
                    requestId
                );
            } catch (Exception e) {
                Optional<InterviewSessionEntity> concurrentlyCreated =
                    persistenceService.findByRequestId(requestId);
                if (concurrentlyCreated.isPresent()) {
                    return getSession(concurrentlyCreated.get().getSessionId());
                }
                log.error("Lasting interview session failed:{}", requestId, e);
                throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to create interview session, please try again");
            }
        } else {
            try {
                persistenceService.saveSession(sessionId, request.resumeId(),
                    questions.size(), questions, request.llmProvider(), skillId, difficulty);
            } catch (Exception e) {
                throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to create interview session, please try again", e);
            }
        }

        // The question is single-pooled before writing a cache and returning the session ID.
        sessionCache.saveSession(
            sessionId,
            request.resumeText() != null ? request.resumeText() : "",
            request.resumeId(),
            null,
            null,
            questions,
            0,
            SessionStatus.CREATED
        );

        return new InterviewSessionDTO(
            sessionId,
            request.resumeText() != null ? request.resumeText() : "",
            questions.size(),
            0,
            questions,
            SessionStatus.CREATED,
            null,
            null
        );
    }

    public InterviewSessionDTO createSessionFromQuestions(List<InterviewQuestionDTO> questions,
                                                          String llmProvider,
                                                          String skillId,
                                                          String difficulty,
                                                          Long knowledgeBaseId,
                                                          String interviewCategory) {
        if (questions == null || questions.isEmpty()) {
            throw new BusinessException(ErrorCode.INTERVIEW_QUESTION_NOT_FOUND, "The interview is not empty.");
        }

        String sessionId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        persistenceService.saveSession(
            sessionId, null, questions.size(), questions, llmProvider, skillId, difficulty,
            "KNOWLEDGE_BASE", knowledgeBaseId, interviewCategory);
        sessionCache.saveSession(sessionId, "", null, knowledgeBaseId, interviewCategory,
            questions, 0, SessionStatus.CREATED);

        return new InterviewSessionDTO(
            sessionId,
            "",
            questions.size(),
            0,
            questions,
            SessionStatus.CREATED,
            knowledgeBaseId,
            interviewCategory
        );
    }

    private String normalizeRequestId(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            return null;
        }

        String normalized = requestId.trim();
        if (!normalized.matches("[A-Za-z0-9_-]{8,64}")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Wrong format for requestID");
        }
        return normalized;
    }

    /**
     * Get Session Information (priority from cache, recovery from database for cache hit)
     */
    public InterviewSessionDTO getSession(String sessionId) {
        return toDTO(sessionCache.getSession(sessionId).orElseGet(() -> restoreOnMiss(sessionId)));
    }

    /**
     * Find and restore unfinished interview sessions
     */
    public Optional<InterviewSessionDTO> findUnfinishedSession(Long resumeId) {
        try {
            // 1. Find first from Redis cache
            Optional<String> cachedSessionIdOpt = sessionCache.findUnfinishedSessionId(resumeId);
            if (cachedSessionIdOpt.isPresent()) {
                String sessionId = cachedSessionIdOpt.get();
                Optional<CachedSession> cachedOpt = sessionCache.getSession(sessionId);
                if (cachedOpt.isPresent() && isUnfinished(cachedOpt.get().getStatus())) {
                    log.debug("Unfinished session from Redis cache: resumeId={}, sessionId={}", resumeId, sessionId);
                    return Optional.of(toDTO(cachedOpt.get()));
                }
            }

            // 2. Cache missed, search from database
            Optional<InterviewSessionEntity> entityOpt = persistenceService.findUnfinishedSession(resumeId);
            if (entityOpt.isEmpty()) {
                return Optional.empty();
            }

            InterviewSessionDTO session = getSession(entityOpt.get().getSessionId());
            if (isUnfinished(session.status())) {
                return Optional.of(session);
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to restore incomplete session", e);
        }
        return Optional.empty();
    }

    private boolean isUnfinished(SessionStatus status) {
        return status == SessionStatus.CREATED || status == SessionStatus.IN_PROGRESS;
    }

    /**
     * Find and restore unfinished interview sessions and throw out anomalies if not available
     */
    public InterviewSessionDTO findUnfinishedSessionOrThrow(Long resumeId) {
        return findUnfinishedSession(resumeId)
            .orElseThrow(() -> new BusinessException(ErrorCode.INTERVIEW_SESSION_NOT_FOUND, "Unfinished interview session not found"));
    }

    /**
     * Restore Sessions from Database and Cache to Redis
     */
    private CachedSession restoreOnMiss(String sessionId) {
        return withSessionLock(sessionId, () -> sessionCache.getSession(sessionId).orElseGet(() -> {
            InterviewSessionEntity entity = persistenceService.findBySessionIdWithResume(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERVIEW_SESSION_NOT_FOUND));
            return restoreSessionFromEntity(entity);
        }));
    }

    private <T> T withSessionLock(String sessionId, LockedOperation<T> operation) {
        // Redisson will automatically renew the period of the locking.
        return redisService.executeWithLock("interview:progress:" + sessionId, 5, -1,
            TimeUnit.SECONDS, operation);
    }

    /**
     * Restore Sessions from Entity and Cache to Redis
     */
    private CachedSession restoreSessionFromEntity(InterviewSessionEntity entity) {
        try {
            // Parsing Question List
            List<InterviewQuestionDTO> questions = objectMapper.readValue(
                entity.getQuestionsJson(),
                new TypeReference<>() {}
            );

            // Restore saved answers
            List<InterviewAnswerEntity> answers = persistenceService.findAnswersBySessionId(entity.getSessionId());
            for (InterviewAnswerEntity answer : answers) {
                int index = answer.getQuestionIndex();
                if (index >= 0 && index < questions.size()) {
                    InterviewQuestionDTO question = questions.get(index);
                    questions.set(index, question.withAnswer(answer.getUserAnswer()));
                }
            }

            SessionStatus status = convertStatus(entity.getStatus());

            // Save to Redis Cache
            sessionCache.saveSession(
                entity.getSessionId(),
                entity.getResume() != null ? entity.getResume().getResumeText() : "",
                entity.getResume() != null ? entity.getResume().getId() : null,
                entity.getKnowledgeBaseId(),
                entity.getInterviewCategory(),
                questions,
                entity.getCurrentQuestionIndex(),
                status
            );

            log.info("Restore Session from Database to Redis: sessionId={}, currentIndex={}, status={}",
                entity.getSessionId(), entity.getCurrentQuestionIndex(), entity.getStatus());

            // Returns cached session
            return sessionCache.getSession(entity.getSessionId()).orElseThrow();
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to resume interview session", e);
        }
    }

    private SessionStatus convertStatus(InterviewSessionEntity.SessionStatus status) {
        return switch (status) {
            case CREATED -> SessionStatus.CREATED;
            case IN_PROGRESS -> SessionStatus.IN_PROGRESS;
            case COMPLETED -> SessionStatus.COMPLETED;
            case EVALUATED -> SessionStatus.EVALUATED;
        };
    }

    /**
     * Get response to current problem (including completion status)
     */
    public Map<String, Object> getCurrentQuestionResponse(String sessionId) {
        InterviewQuestionDTO question = getCurrentQuestion(sessionId);
        if (question == null) {
            return Map.of(
                "completed", true,
                "message", "All questions answered."
            );
        }
        return Map.of(
            "completed", false,
            "question", question
        );
    }

    /**
     * Get Current Problem
     */
    public InterviewQuestionDTO getCurrentQuestion(String sessionId) {
        return withSessionLock(sessionId, () -> readCurrentQuestion(sessionId));
    }

    private InterviewQuestionDTO readCurrentQuestion(String sessionId) {
        CachedSession session = getOrRestoreSession(sessionId);
        List<InterviewQuestionDTO> questions = session.getQuestions(objectMapper);

        if (session.getCurrentIndex() >= questions.size()) {
            return null; // All questions answered.
        }

        // Update Status is In progress
        if (session.getStatus() == SessionStatus.CREATED) {
            session.setStatus(SessionStatus.IN_PROGRESS);
            sessionCache.updateSessionStatus(sessionId, SessionStatus.IN_PROGRESS);

            // Synchronize to Database
            try {
                persistenceService.updateSessionStatus(sessionId,
                    InterviewSessionEntity.SessionStatus.IN_PROGRESS);
            } catch (Exception e) {
                log.warn("Could not close temporary folder: %s: {}", e.getMessage());
            }
        }

        return questions.get(session.getCurrentIndex());
    }

    /**
     * Submit Answers (and go to the next question)
     * If the last question is, the automatic trigger is the accelerator.
     */
    public SubmitAnswerResponse submitAnswer(SubmitAnswerRequest request) {
        return withSessionLock(request.sessionId(), () -> submitCurrentAnswer(request));
    }

    private SubmitAnswerResponse submitCurrentAnswer(SubmitAnswerRequest request) {
        CachedSession session = getOrRestoreSession(request.sessionId());
        List<InterviewQuestionDTO> questions = session.getQuestions(objectMapper);

        int index = request.questionIndex();
        if (index < 0 || index >= questions.size()) {
            throw new BusinessException(ErrorCode.INTERVIEW_QUESTION_NOT_FOUND, "Invalid problem index: " + index);
        }

        // Update the answer to the question
        InterviewQuestionDTO question = questions.get(index);
        InterviewQuestionDTO answeredQuestion = question.withAnswer(request.answer());
        questions.set(index, answeredQuestion);

        // Move to Next Question
        int newIndex = index + 1;

        // Check if all is complete
        boolean hasNextQuestion = newIndex < questions.size();
        InterviewQuestionDTO nextQuestion = hasNextQuestion ? questions.get(newIndex) : null;

        SessionStatus newStatus = hasNextQuestion ? SessionStatus.IN_PROGRESS : SessionStatus.COMPLETED;

        // The session lock is also held when the backfilling is done. The process is re-established when the database is submitted and exits.
        if (session.getStatus() == SessionStatus.COMPLETED || session.getStatus() == SessionStatus.EVALUATED) {
            throw new BusinessException(ErrorCode.INTERVIEW_ALREADY_COMPLETED, "The interview is over.");
        }
        if (index != session.getCurrentIndex()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "The interview has changed. Please continue after refreshing.");
        }
        sessionCache.invalidateProgress(request.sessionId());
        try {
            persistenceService.submitAnswer(request, question, newIndex, !hasNextQuestion);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERVIEW_ANSWER_SAVE_FAILED, "Saving the answer failed. Please try again later.", e);
        }

        try {
            sessionCache.saveProgress(session, questions, newIndex, newStatus);
        } catch (Exception e) {
            log.warn("Interview progress is in stock, Cache failed: sessionId={}", request.sessionId(), e);
        }
        if (!hasNextQuestion) {
            evaluateStreamProducer.sendEvaluateTask(request.sessionId());
        }

        log.info("Conversation {} Submission of answers: Question{}, surplus{}Title",
            request.sessionId(), index, questions.size() - newIndex);

        return new SubmitAnswerResponse(
            hasNextQuestion,
            nextQuestion,
            newIndex,
            questions.size()
        );
    }

    /**
     * Resuspend Answer (no Next Question)
     */
    public void saveAnswer(SubmitAnswerRequest request) {
        withSessionLock(request.sessionId(), () -> {
            saveCurrentDraft(request);
            return null;
        });
    }

    private void saveCurrentDraft(SubmitAnswerRequest request) {
        CachedSession session = getOrRestoreSession(request.sessionId());
        List<InterviewQuestionDTO> questions = session.getQuestions(objectMapper);

        int index = request.questionIndex();
        if (index < 0 || index >= questions.size()) {
            throw new BusinessException(ErrorCode.INTERVIEW_QUESTION_NOT_FOUND, "Invalid problem index: " + index);
        }

        if (session.getStatus() == SessionStatus.COMPLETED || session.getStatus() == SessionStatus.EVALUATED
                || index != session.getCurrentIndex()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "The interview has changed schedule. Please refresh and save it for the rest of the time.");
        }

        // Update the answer to the question
        InterviewQuestionDTO question = questions.get(index);
        InterviewQuestionDTO answeredQuestion = question.withAnswer(request.answer());
        questions.set(index, answeredQuestion);

        // Update Redis Cache
        sessionCache.saveProgress(session, questions, index, SessionStatus.IN_PROGRESS);

        // Save answer to database (not update currentIndex)
        try {
            persistenceService.saveAnswer(
                request.sessionId(), index,
                question.question(), question.category(),
                request.answer(), 0, null
            );
            persistenceService.updateSessionStatus(request.sessionId(),
                InterviewSessionEntity.SessionStatus.IN_PROGRESS);
        } catch (Exception e) {
            log.warn("Failed to save the answer to the database: sessionId={}", request.sessionId(), e);
        }

        log.info("Conversation {} Resuspend Answer: Question{}", request.sessionId(), index);
    }

    /**
     * Advance submission (trigger appetizing a step evaluation)
     */
    public void completeInterview(String sessionId) {
        withSessionLock(sessionId, () -> {
            completeSession(sessionId);
            return null;
        });
    }

    private void completeSession(String sessionId) {
        CachedSession session = getOrRestoreSession(sessionId);

        if (session.getStatus() == SessionStatus.COMPLETED || session.getStatus() == SessionStatus.EVALUATED) {
            throw new BusinessException(ErrorCode.INTERVIEW_ALREADY_COMPLETED);
        }

        // Update Redis Cache
        sessionCache.updateSessionStatus(sessionId, SessionStatus.COMPLETED);

        // Update database status
        try {
            persistenceService.updateSessionStatus(sessionId,
                InterviewSessionEntity.SessionStatus.COMPLETED);
            // Set the assessment status to PENDING
            persistenceService.updateEvaluateStatus(sessionId, AsyncTaskStatus.PENDING, null);
        } catch (Exception e) {
            log.warn("Could not close temporary folder: %s: {}", e.getMessage());
        }

        // Send Evaluation Task to Redis Stream
        evaluateStreamProducer.sendEvaluateTask(sessionId);

        log.info("Conversation {} Advance papers, assessment missions in progress.", sessionId);
    }

    /**
     * Fetch or restore session (priority from cache)
     */
    private CachedSession getOrRestoreSession(String sessionId) {
        // 1. Try to fetch from Redis cache
        Optional<CachedSession> cachedOpt = sessionCache.getSession(sessionId);
        if (cachedOpt.isPresent()) {
            // Refresh TTL
            sessionCache.refreshSessionTTL(sessionId);
            return cachedOpt.get();
        }

        // 2. Cache missed, recovery from database
        return restoreOnMiss(sessionId);
    }

    /**
     * Generate assessment reports
     */
    public InterviewReportDTO generateReport(String sessionId) {
        CachedSession session = getOrRestoreSession(sessionId);

        if (session.getStatus() != SessionStatus.COMPLETED && session.getStatus() != SessionStatus.EVALUATED) {
            throw new BusinessException(ErrorCode.INTERVIEW_NOT_COMPLETED, "The interview is not complete. It's not gonna generate the report.");
        }

        log.info("Generate interview reports: {}", sessionId);

        List<InterviewQuestionDTO> questions = session.getQuestions(objectMapper);

        // Get LLM Client
        String provider = null;
        Optional<InterviewSessionEntity> entityOpt = persistenceService.findBySessionId(sessionId);
        if (entityOpt.isPresent()) {
            provider = entityOpt.get().getLlmProvider();
        }
        ChatClient chatClient = llmProviderRegistry.getChatClientOrDefault(provider);

        InterviewReportDTO report = evaluationService.evaluateInterview(
            chatClient,
            sessionId,
            session.getResumeText(),
            questions
        );

        // Update Redis Cache
        sessionCache.updateSessionStatus(sessionId, SessionStatus.EVALUATED);

        // Save Report to Database
        try {
            persistenceService.saveReport(sessionId, report);
        } catch (Exception e) {
            log.warn("Could not close temporary folder: %s: {}", e.getMessage());
        }

        return report;
    }

    /**
     * Convert cache session to DTO
     */
    private InterviewSessionDTO toDTO(CachedSession session) {
        List<InterviewQuestionDTO> questions = session.getQuestions(objectMapper);
        return new InterviewSessionDTO(
            session.getSessionId(),
            session.getResumeText(),
            questions.size(),
            session.getCurrentIndex(),
            questions,
            session.getStatus(),
            session.getKnowledgeBaseId(),
            session.getInterviewCategory()
        );
    }
}
