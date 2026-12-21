package interview.guide.infrastructure.redis;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.modules.interview.model.InterviewQuestionDTO;
import interview.guide.modules.interview.model.InterviewSessionDTO.SessionStatus;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.Serializable;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Interview Session Redis Cache
 * Manage interview session storage in Redis
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewSessionCache {

    private final RedisService redisService;
    private final ObjectMapper objectMapper;

    /**
     * Cache Key Prefix
     */
    private static final String SESSION_KEY_PREFIX = "interview:session:";

    /**
     * Map prefix for resume ID to session ID (for searching for incomplete session)
     */
    private static final String RESUME_SESSION_KEY_PREFIX = "interview:resume:";

    /**
     * Default expiration time of session (24 hours)
     */
    private static final Duration SESSION_TTL = Duration.ofHours(24);

    /**
     * Cached session data
     */
    @Data
    public static class CachedSession implements Serializable {
        private String sessionId;
        private String resumeText;
        private Long resumeId;
        private Long knowledgeBaseId;
        private String interviewCategory;
        private String questionsJson;  // Question List for Sequencing
        private int currentIndex;
        private SessionStatus status;

        public CachedSession() {
        }

        public CachedSession(String sessionId, String resumeText, Long resumeId, Long knowledgeBaseId,
                            String interviewCategory,
                            List<InterviewQuestionDTO> questions, int currentIndex,
                            SessionStatus status, ObjectMapper objectMapper) {
            this.sessionId = sessionId;
            this.resumeText = resumeText;
            this.resumeId = resumeId;
            this.knowledgeBaseId = knowledgeBaseId;
            this.interviewCategory = interviewCategory;
            this.currentIndex = currentIndex;
            this.status = status;
            try {
                this.questionsJson = objectMapper.writeValueAsString(questions);
            } catch (JacksonException e) {
                throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to list the serial problem list", e);
            }
        }

        public List<InterviewQuestionDTO> getQuestions(ObjectMapper objectMapper) {
            try {
                return objectMapper.readValue(questionsJson, new TypeReference<>() {});
            } catch (JacksonException e) {
                throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Counter-Serial Problem List Failed");
            }
        }
    }

    /**
     * Save Session to Cache
     */
    public void saveSession(String sessionId, String resumeText, Long resumeId, Long knowledgeBaseId,
                           String interviewCategory,
                           List<InterviewQuestionDTO> questions, int currentIndex,
                           SessionStatus status) {
        String key = buildSessionKey(sessionId);
        CachedSession cachedSession = new CachedSession(
            sessionId, resumeText, resumeId, knowledgeBaseId, interviewCategory,
            questions, currentIndex, status, objectMapper
        );

        redisService.set(key, cachedSession, SESSION_TTL);

        // Create a map relationship (for finding incomplete sessions) if there is a resumeID
        if (resumeId != null && isUnfinishedStatus(status)) {
            saveResumeSessionMapping(resumeId, sessionId);
        }

        log.debug("Session cached: sessionId={}, resumeId={}, kbId={}, status={}",
            sessionId, resumeId, knowledgeBaseId, status);
    }

    /**
     * Fetch cached session
     */
    public Optional<CachedSession> getSession(String sessionId) {
        String key = buildSessionKey(sessionId);
        CachedSession session = redisService.get(key);
        if (session != null) {
            log.debug("Fetch Session from Cache: sessionId={}", sessionId);
            return Optional.of(session);
        }
        return Optional.empty();
    }

    /**
     * Update Session Status
     */
    public void updateSessionStatus(String sessionId, SessionStatus status) {
        getSession(sessionId).ifPresent(session -> {
            session.setStatus(status);
            String key = buildSessionKey(sessionId);
            redisService.set(key, session, SESSION_TTL);

            // Remove Map if Session Completed
            if (!isUnfinishedStatus(status) && session.getResumeId() != null) {
                removeResumeSessionMapping(session.getResumeId(), sessionId);
            }

            log.debug("Update Session Status: sessionId={}, status={}", sessionId, status);
        });
    }

    /**
     * A full session written after this answer is given to avoid readers seeing non-synchronous questions, answers and status.
     */
    public void saveProgress(CachedSession session, List<InterviewQuestionDTO> questions,
                             int index, SessionStatus status) {
        session.setQuestionsJson(objectMapper.writeValueAsString(questions));
        session.setCurrentIndex(index);
        session.setStatus(status);
        redisService.set(buildSessionKey(session.getSessionId()), session, SESSION_TTL);
        if (!isUnfinishedStatus(status) && session.getResumeId() != null) {
            removeResumeSessionMapping(session.getResumeId(), session.getSessionId());
        }
    }

    public void invalidateProgress(String sessionId) {
        redisService.delete(buildSessionKey(sessionId));
    }

    /**
     * Remove Session Cache
     */
    public void deleteSession(String sessionId) {
        getSession(sessionId).ifPresent(session -> {
            if (session.getResumeId() != null) {
                removeResumeSessionMapping(session.getResumeId(), sessionId);
            }
        });

        String key = buildSessionKey(sessionId);
        redisService.delete(key);
        log.debug("Delete Session Cache: sessionId={}", sessionId);
    }

    /**
     * Find incomplete session ID based on CV ID
     */
    public Optional<String> findUnfinishedSessionId(Long resumeId) {
        String key = buildResumeSessionKey(resumeId);
        String sessionId = redisService.get(key);
        if (sessionId != null) {
            // Verify whether the session is still in place and not finished
            Optional<CachedSession> sessionOpt = getSession(sessionId);
            if (sessionOpt.isPresent() && isUnfinishedStatus(sessionOpt.get().getStatus())) {
                return Optional.of(sessionId);
            } else {
                // Session no longer exists or finished, clean map
                redisService.delete(key);
            }
        }
        return Optional.empty();
    }

    /**
     * Refresh session expiration date
     */
    public void refreshSessionTTL(String sessionId) {
        String key = buildSessionKey(sessionId);
        redisService.expire(key, SESSION_TTL);
    }

    /**
     * Check whether sessions are in cache
     */
    public boolean exists(String sessionId) {
        String key = buildSessionKey(sessionId);
        return redisService.exists(key);
    }

    // == sync, corrected by elderman == ====================

    private String buildSessionKey(String sessionId) {
        return SESSION_KEY_PREFIX + sessionId;
    }

    private String buildResumeSessionKey(Long resumeId) {
        return RESUME_SESSION_KEY_PREFIX + resumeId;
    }

    private void saveResumeSessionMapping(Long resumeId, String sessionId) {
        String key = buildResumeSessionKey(resumeId);
        redisService.set(key, sessionId, SESSION_TTL);
    }

    private void removeResumeSessionMapping(Long resumeId, String sessionId) {
        String key = buildResumeSessionKey(resumeId);
        String currentSessionId = redisService.get(key);
        // Delete only when this sessionId is currently being mapped
        if (sessionId.equals(currentSessionId)) {
            redisService.delete(key);
        }
    }

    private boolean isUnfinishedStatus(SessionStatus status) {
        return status == SessionStatus.CREATED || status == SessionStatus.IN_PROGRESS;
    }
}
