package interview.guide.infrastructure.mapper;

import interview.guide.modules.interview.model.InterviewAnswerEntity;
import interview.guide.modules.interview.model.InterviewDetailDTO;
import interview.guide.modules.interview.model.InterviewHistoryItemDTO;
import interview.guide.modules.interview.model.InterviewReportDTO;
import interview.guide.modules.interview.model.InterviewSessionEntity;
import org.mapstruct.*;

import java.util.List;
import java.util.function.Function;

/**
 * Interview-related object mapr
 * Auto-generated conversion code using MapStruct
 * <p>
 * Note: JSON field needs manual processing on Service floor
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface InterviewMapper {

    // == sync, corrected by elderman == ==========

    /**
     * Translating interview answer entity to question assessment details
     */
    @Mapping(target = "questionIndex", source = "questionIndex", qualifiedByName = "nullIndexToZero")
    @Mapping(target = "question", source = "question")
    @Mapping(target = "category", source = "category")
    @Mapping(target = "userAnswer", source = "userAnswer")
    @Mapping(target = "score", source = "score", qualifiedByName = "nullScoreToZero")
    @Mapping(target = "feedback", source = "feedback")
    InterviewReportDTO.QuestionEvaluation toQuestionEvaluation(InterviewAnswerEntity entity);

    /**
     * Batch-to-Adviser Answer Entity
     */
    List<InterviewReportDTO.QuestionEvaluation> toQuestionEvaluations(List<InterviewAnswerEntity> entities);

    // == sync, corrected by elderman == @elder_man ==========

    /**
     * InterviewAnswerEntity to AnswerDetailDTO
     * Note: KeyPoints need to be passed on from JSON
     */
    @Mapping(target = "keyPoints", source = "keyPoints")
    InterviewDetailDTO.AnswerDetailDTO toAnswerDetailDTO(
        InterviewAnswerEntity entity,
        List<String> keyPoints
    );

    /**
     * Bulk Conversion (need to be treated in Service Layer
     */
    default List<InterviewDetailDTO.AnswerDetailDTO> toAnswerDetailDTOList(
        List<InterviewAnswerEntity> entities,
        Function<InterviewAnswerEntity, List<String>> keyPointsExtractor
    ) {
        return entities.stream()
            .map(e -> toAnswerDetailDTO(e, keyPointsExtractor.apply(e)))
            .toList();
    }

    // == sync, corrected by elderman == ==========

    /**
     * InterviewSessionEntity to InterviewDetailDTO
     * Note: Quesions, strengths, applications, referenceAnswers, answers need to be handled on Service Layer
     */
    @Mapping(target = "status", expression = "java(session.getStatus().toString())")
    @Mapping(target = "evaluateStatus", expression = "java(session.getEvaluateStatus() != null ? session.getEvaluateStatus().name() : null)")
    @Mapping(target = "evaluateError", source = "session.evaluateError")
    @Mapping(target = "questions", source = "questions")
    @Mapping(target = "strengths", source = "strengths")
    @Mapping(target = "improvements", source = "improvements")
    @Mapping(target = "referenceAnswers", source = "referenceAnswers")
    @Mapping(target = "answers", source = "answers")
    InterviewDetailDTO toDetailDTO(
        InterviewSessionEntity session,
        List<Object> questions,
        List<String> strengths,
        List<String> improvements,
        List<Object> referenceAnswers,
        List<InterviewDetailDTO.AnswerDetailDTO> answers
    );

    // == sync, corrected by elderman == ==========

    /**
     * Update InterviewSsessionEntity from InterviewReportDTO
     * Note: JSON field needs separate settings in Service layer
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "sessionId", ignore = true)
    @Mapping(target = "resume", ignore = true)
    @Mapping(target = "totalQuestions", ignore = true)
    @Mapping(target = "currentQuestionIndex", ignore = true)
    @Mapping(target = "questionsJson", ignore = true)
    @Mapping(target = "strengthsJson", ignore = true)
    @Mapping(target = "improvementsJson", ignore = true)
    @Mapping(target = "referenceAnswersJson", ignore = true)
    @Mapping(target = "answers", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "completedAt", ignore = true)
    void updateSessionFromReport(InterviewReportDTO report, @MappingTarget InterviewSessionEntity session);

    // == sync, corrected by elderman == ==========

    /**
     * InterviewSessionEntity Converted to Interview History List Item DTO
     */
    default InterviewHistoryItemDTO toInterviewHistoryItem(InterviewSessionEntity session) {
        return new InterviewHistoryItemDTO(
            session.getId(),
            session.getSessionId(),
            session.getTotalQuestions(),
            session.getStatus().toString(),
            session.getEvaluateStatus() != null ? session.getEvaluateStatus().name() : null,
            session.getEvaluateError(),
            session.getOverallScore(),
            session.getCreatedAt(),
            session.getCompletedAt()
        );
    }

    /**
     * Batch-convert interview history
     */
    default List<InterviewHistoryItemDTO> toInterviewHistoryList(List<InterviewSessionEntity> sessions) {
        return sessions.stream()
            .map(this::toInterviewHistoryItem)
            .toList();
    }

    // == sync, corrected by elderman == @elder_man ==========

    @Named("nullIndexToZero")
    default int nullIndexToZero(Integer value) {
        return value != null ? value : 0;
    }

    @Named("nullScoreToZero")
    default int nullScoreToZero(Integer value) {
        return value != null ? value : 0;
    }
}
