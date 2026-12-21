package interview.guide.modules.interview.service;

import interview.guide.common.evaluation.EvaluationReport;
import interview.guide.common.evaluation.QaRecord;
import interview.guide.common.evaluation.UnifiedEvaluationService;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.log.ErrorLogSanitizer;
import interview.guide.modules.interview.model.InterviewQuestionDTO;
import interview.guide.modules.interview.model.InterviewReportDTO;
import interview.guide.modules.interview.model.InterviewReportDTO.CategoryScore;
import interview.guide.modules.interview.model.InterviewReportDTO.QuestionEvaluation;
import interview.guide.modules.interview.model.InterviewReportDTO.ReferenceAnswer;
import interview.guide.modules.interview.skill.InterviewSkillService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Answers assessment service for text interviews
 * Function: DTO adaptor to convert the InternetQuestionDTO to Universal QaRecord, calling United Environmental Service
 */
@Service
public class AnswerEvaluationService {

    private static final Logger log = LoggerFactory.getLogger(AnswerEvaluationService.class);

    private final UnifiedEvaluationService unifiedEvaluationService;
    private final InterviewPersistenceService persistenceService;
    private final InterviewSkillService skillService;

    public AnswerEvaluationService(UnifiedEvaluationService unifiedEvaluationService,
                                   InterviewPersistenceService persistenceService,
                                   InterviewSkillService skillService) {
        this.unifiedEvaluationService = unifiedEvaluationService;
        this.persistenceService = persistenceService;
        this.skillService = skillService;
    }

    /**
     * Evaluation of full interviews and generation of reports
     */
    public InterviewReportDTO evaluateInterview(ChatClient chatClient, String sessionId, String resumeText,
                                                 List<InterviewQuestionDTO> questions) {
        log.info("Start of evaluation interviews: {}Total{}Title", sessionId, questions.size());

        try {
            // Change to General Questions & Answers
            List<QaRecord> qaRecords = questions.stream()
                .map(q -> new QaRecord(q.questionIndex(), q.question(), q.category(), q.userAnswer(),
                    q.isFollowUp(), q.parentQuestionIndex()))
                .toList();

            String referenceContext = buildQuestionReferenceContext(questions);
            if (referenceContext.isBlank()) {
                referenceContext = skillService.buildEvaluationReferenceSectionSafe(
                    persistenceService.findBySessionId(sessionId)
                        .map(s -> s.getSkillId())
                        .orElse(null)
                );
            }

            // Call for common assessment services
            EvaluationReport report = unifiedEvaluationService.evaluate(
                chatClient, sessionId, qaRecords, resumeText, referenceContext
            );

            // Convert to DTO for text interview
            return withQuestionReferences(toInterviewReportDTO(report), questions);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Interview evaluation failed: {}", ErrorLogSanitizer.summarize(e),
                ErrorLogSanitizer.forLogging(e));
            throw new BusinessException(ErrorCode.INTERVIEW_EVALUATION_FAILED,
                "Interview evaluation failed");
        }
    }

    private InterviewReportDTO toInterviewReportDTO(EvaluationReport report) {
        return new InterviewReportDTO(
            report.sessionId(),
            report.totalQuestions(),
            report.overallScore(),
            report.categoryScores().stream()
                .map(cs -> new CategoryScore(cs.category(), cs.score(), cs.questionCount()))
                .toList(),
            report.questionDetails().stream()
                .map(qe -> new QuestionEvaluation(qe.questionIndex(), qe.question(), qe.category(),
                    qe.userAnswer(), qe.score(), qe.feedback()))
                .toList(),
            report.overallFeedback(),
            report.strengths(),
            report.improvements(),
            report.referenceAnswers().stream()
                .map(ra -> new ReferenceAnswer(ra.questionIndex(), ra.question(),
                    ra.referenceAnswer(), ra.keyPoints()))
                .toList()
        );
    }

    private InterviewReportDTO withQuestionReferences(InterviewReportDTO report,
                                                      List<InterviewQuestionDTO> questions) {
        List<InterviewReportDTO.ReferenceAnswer> references = report.referenceAnswers().stream()
            .map(reference -> {
                InterviewQuestionDTO question = questions.stream()
                    .filter(item -> item.questionIndex() == reference.questionIndex())
                    .findFirst()
                    .orElse(null);
                if (question == null || question.referenceAnswer() == null
                    || question.referenceAnswer().isBlank()) {
                    return reference;
                }
                return new InterviewReportDTO.ReferenceAnswer(
                    reference.questionIndex(),
                    reference.question(),
                    question.referenceAnswer(),
                    question.keyPoints() != null ? question.keyPoints() : List.of()
                );
            })
            .toList();
        return new InterviewReportDTO(
            report.sessionId(),
            report.totalQuestions(),
            report.overallScore(),
            report.categoryScores(),
            report.questionDetails(),
            report.overallFeedback(),
            report.strengths(),
            report.improvements(),
            references
        );
    }

    private String buildQuestionReferenceContext(List<InterviewQuestionDTO> questions) {
        StringBuilder sb = new StringBuilder();
        for (InterviewQuestionDTO question : questions) {
            if (!hasQuestionReference(question)) {
                continue;
            }
            sb.append("Problem").append(question.questionIndex() + 1).append(": ")
                .append(question.question()).append('\n');
            appendIfPresent(sb, "Reference to the answer", question.referenceAnswer());
            if (question.keyPoints() != null && !question.keyPoints().isEmpty()) {
                sb.append("Points of score: ").append(String.join("；", question.keyPoints())).append('\n');
            }
            appendIfPresent(sb, "Rule of scoring", question.scoringRubric());
            sb.append('\n');
        }
        return sb.toString();
    }

    private boolean hasQuestionReference(InterviewQuestionDTO question) {
        return hasText(question.referenceAnswer())
            || hasText(question.scoringRubric())
            || (question.keyPoints() != null && !question.keyPoints().isEmpty());
    }

    private void appendIfPresent(StringBuilder sb, String label, String value) {
        if (hasText(value)) {
            sb.append(label).append(": ").append(value.trim()).append('\n');
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
