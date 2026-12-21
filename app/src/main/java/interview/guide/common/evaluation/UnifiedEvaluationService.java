package interview.guide.common.evaluation;

import interview.guide.common.ai.StructuredOutputInvoker;
import interview.guide.common.evaluation.EvaluationReport.CategoryScore;
import interview.guide.common.evaluation.EvaluationReport.QuestionEvaluation;
import interview.guide.common.evaluation.EvaluationReport.ReferenceAnswer;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.log.ErrorLogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Unified interview assessment service
 * Common assessment logic for text and voice interviews: batch evaluation + structured output + secondary summary + downgrade
 */
@Service
public class UnifiedEvaluationService {

    private static final Logger log = LoggerFactory.getLogger(UnifiedEvaluationService.class);
    private static final int MAX_REFERENCE_CONTEXT_CHARS = 6000;

    private final PromptTemplate systemPromptTemplate;
    private final PromptTemplate userPromptTemplate;
    private final BeanOutputConverter<BatchReportDTO> outputConverter;
    private final PromptTemplate summarySystemPromptTemplate;
    private final PromptTemplate summaryUserPromptTemplate;
    private final BeanOutputConverter<SummaryDTO> summaryOutputConverter;
    private final StructuredOutputInvoker structuredOutputInvoker;
    private final int evaluationBatchSize;
    private final boolean fallbackSplitEnabled;
    private final int fallbackMaxExtraCalls;
    private final int fallbackMinGroups;
    private final ResourceLoader resourceLoader;

    // Batch assessment results
    record BatchReportDTO(
        int overallScore,
        String overallFeedback,
        List<String> strengths,
        List<String> improvements,
        List<QuestionEvalDTO> questionEvaluations
    ) {}

    record QuestionEvalDTO(
        int questionIndex,
        int score,
        String feedback,
        String referenceAnswer,
        List<String> keyPoints
    ) {}

    private record BatchResult(
        List<Integer> questionIndexes,
        BatchReportDTO report
    ) {}

    /**
     * Questions and answers: undisclosed units of the main question and its pursuit
     */
    private record QaGroup(List<QaRecord> records) {}

    record SummaryDTO(
        String overallFeedback,
        List<String> strengths,
        List<String> improvements
    ) {}

    public UnifiedEvaluationService(
            StructuredOutputInvoker structuredOutputInvoker,
            ResourceLoader resourceLoader,
            InterviewEvaluationProperties evaluationProperties) throws IOException {
        this.structuredOutputInvoker = structuredOutputInvoker;
        this.resourceLoader = resourceLoader;
        this.systemPromptTemplate = new PromptTemplate(loadPrompt(evaluationProperties.getSystemPromptPath()));
        this.userPromptTemplate = new PromptTemplate(loadPrompt(evaluationProperties.getUserPromptPath()));
        this.outputConverter = new BeanOutputConverter<>(BatchReportDTO.class);
        this.summarySystemPromptTemplate = new PromptTemplate(loadPrompt(evaluationProperties.getSummarySystemPromptPath()));
        this.summaryUserPromptTemplate = new PromptTemplate(loadPrompt(evaluationProperties.getSummaryUserPromptPath()));
        this.summaryOutputConverter = new BeanOutputConverter<>(SummaryDTO.class);
        this.evaluationBatchSize = Math.max(1, evaluationProperties.getBatchSize());
        this.fallbackSplitEnabled = evaluationProperties.isFallbackSplitEnabled();
        this.fallbackMaxExtraCalls = Math.max(0, evaluationProperties.getFallbackMaxExtraCalls());
        this.fallbackMinGroups = Math.max(2, evaluationProperties.getFallbackMinGroups());
    }

    /**
     * Evaluation interview question-and-answer (text and voice usage)
     *
     * @param chatClient  LLM Client
     * @param sessionId   Session ID (for log)
     * @param qaRecords   Question and answer sheet list
     * @param resumeText  Curricula vitae (optional, non-utilized)
     * @return Assessment report
     */
    public EvaluationReport evaluate(ChatClient chatClient,
                                     String sessionId,
                                     List<QaRecord> qaRecords,
                                     String resumeText) {
        return evaluate(chatClient, sessionId, qaRecords, resumeText, null);
    }

    public EvaluationReport evaluate(ChatClient chatClient,
                                     String sessionId,
                                     List<QaRecord> qaRecords,
                                     String resumeText,
                                     String referenceContext) {
        log.info("Evaluating interview: sessionId={}, questions={}", sessionId, qaRecords.size());

        String resumeContext = resumeText != null ? resumeText : "";
        // Super Long CV cut, pre-retention 3000 characters (approximately 1500~2000 tokens) to avoid extreme token overconsumption
        if (resumeContext.length() > 3000) {
            resumeContext = resumeContext.substring(0, 3000) + "\n... (Vocabulary content too long, cut off)";
        }
        String referenceBaseline = referenceContext != null ? referenceContext.trim() : "";
        if (referenceBaseline.length() > MAX_REFERENCE_CONTEXT_CHARS) {
            referenceBaseline = referenceBaseline.substring(0, MAX_REFERENCE_CONTEXT_CHARS)
                + "\n... (Reference baseline too long, cut off)";
        }

        // Batch assessment
        List<BatchResult> batchResults = evaluateInBatches(
            chatClient, sessionId, resumeContext, qaRecords, referenceBaseline
        );

        // Merge Batch Results
        List<QuestionEvalDTO> mergedEvaluations = mergeQuestionEvaluations(batchResults);
        String fallbackFeedback = mergeOverallFeedback(batchResults);
        List<String> fallbackStrengths = mergeListItems(batchResults, true);
        List<String> fallbackImprovements = mergeListItems(batchResults, false);

        // Second Summary
        SummaryDTO summary = summarizeBatchResults(
            chatClient, sessionId, resumeContext, referenceBaseline, qaRecords,
            mergedEvaluations, fallbackFeedback, fallbackStrengths, fallbackImprovements
        );

        return buildReport(sessionId, qaRecords, mergedEvaluations,
            summary.overallFeedback(), summary.strengths(), summary.improvements());
    }

    private String loadPrompt(String path) throws IOException {
        Resource resource = resourceLoader.getResource(path);
        return resource.getContentAsString(StandardCharsets.UTF_8);
    }

    private List<BatchResult> evaluateInBatches(ChatClient chatClient, String sessionId,
                                                 String resumeContext, List<QaRecord> qaRecords,
                                                 String referenceContext) {
        List<BatchResult> results = new ArrayList<>();
        int[] extraBudget = {fallbackMaxExtraCalls};
        for (List<QaGroup> batchGroups : packBatches(buildGroups(qaRecords))) {
            List<QaRecord> flattened = batchGroups.stream()
                .flatMap(group -> group.records().stream()).toList();
            BatchReportDTO report = evaluateBatch(chatClient, sessionId, resumeContext,
                referenceContext, flattened);
            if (report == null && fallbackSplitEnabled) {
                report = recoverBatch(chatClient, sessionId, resumeContext, referenceContext,
                    batchGroups, extraBudget, 0);
            }
            results.add(new BatchResult(
                flattened.stream().map(QaRecord::questionIndex).toList(), report));
        }
        return results;
    }

    /**
     * Reverts in two groups after batch failure. No call to failed group collection:
     * (a) Easily split (group > = fallback MinGroups) immediately at two points, each at the right and left of the evaluate (budget consumption) before returning to the failure;
     * The undiscreet time is one budget period and one budget period is tried, but the failure is the failure of the entire section. The questions group is an undisclosable unit and is never broken.
     */
    private BatchReportDTO recoverBatch(ChatClient chatClient, String sessionId, String resumeContext,
                                        String referenceContext, List<QaGroup> groups,
                                        int[] extraBudget, int depth) {
        List<Integer> indexes = groups.stream()
            .flatMap(g -> g.records().stream()).map(QaRecord::questionIndex).toList();
        if (extraBudget[0] <= 0) {
            log.warn("Assessment of batch recovery budget depleted, downgraded: sessionId={}, groups={}, size={}, depth={}, failedIndexes={}",
                sessionId, groups.size(), indexes.size(), depth, indexes);
            return degradedReport(indexes);
        }
        if (groups.size() >= fallbackMinGroups) {
            int mid = groups.size() / 2;
            List<List<QaGroup>> halves = List.of(groups.subList(0, mid), groups.subList(mid, groups.size()));
            // Half of the brothers are evaluated (health side gets budget) and the failure side is drilled down.
            BatchReportDTO[] halfReports = new BatchReportDTO[halves.size()];
            boolean[] halfFailed = new boolean[halves.size()];
            for (int i = 0; i < halves.size(); i++) {
                List<QaRecord> flattened = halves.get(i).stream()
                    .flatMap(g -> g.records().stream()).toList();
                if (extraBudget[0] <= 0) {
                    halfReports[i] = degradedReport(
                        flattened.stream().map(QaRecord::questionIndex).toList());
                    continue;
                }
                extraBudget[0] = extraBudget[0] - 1;
                halfReports[i] = evaluateBatch(chatClient, sessionId, resumeContext,
                    referenceContext, flattened);
                halfFailed[i] = halfReports[i] == null;
            }
            List<QuestionEvalDTO> merged = new ArrayList<>();
            for (int i = 0; i < halves.size(); i++) {
                List<QaRecord> flattened = halves.get(i).stream()
                    .flatMap(g -> g.records().stream()).toList();
                if (halfFailed[i]) {
                    halfReports[i] = recoverBatch(chatClient, sessionId, resumeContext, referenceContext,
                        halves.get(i), extraBudget, depth + 1);
                }
                merged.addAll(halfReports[i].questionEvaluations() != null
                    ? halfReports[i].questionEvaluations() : degradedReport(
                        flattened.stream().map(QaRecord::questionIndex).toList()).questionEvaluations());
            }
            return new BatchReportDTO(0, "", List.of(), List.of(), merged);
        }
        // Non-renewal: once after the entire paragraph (budget consumption), the paragraph is downgraded if it fails
        List<QaRecord> flattened = groups.stream().flatMap(g -> g.records().stream()).toList();
        extraBudget[0] = extraBudget[0] - 1;
        BatchReportDTO retried = evaluateBatch(chatClient, sessionId, resumeContext,
            referenceContext, flattened);
        if (retried == null) {
            log.warn("Assessment batch recovery ultimately failed, demotion: sessionId={}, groups={}, size={}, depth={}, failedIndexes={}",
                sessionId, groups.size(), indexes.size(), depth, indexes);
            return degradedReport(indexes);
        }
        return retried;
    }

    /**
     * A dramatic downgrading result: 0 points + "System downgrade after model evaluation failed" feedback.
     * Distinguished from the default downline for the non-indexing of the merge stage, does not disguise itself as a true rating.
     */
    private BatchReportDTO degradedReport(List<Integer> indexes) {
        List<QuestionEvalDTO> evaluations = indexes.stream()
            .map(index -> new QuestionEvalDTO(index, 0,
                "The model could not evaluate this answer. No score was assigned.", "", List.of()))
            .toList();
        return new BatchReportDTO(0, "Evaluation could not be completed.", List.of(), List.of(), evaluations);
    }

    /**
     * (a) Set up question and answer groups in the input order: the main problem is the group, Key, and the legal question is traced to the parent group;
     * Father problems do not exist, parent indexes point to the downgrading of unusual relationships like future topics into independent groups and alerts
     */
    private List<QaGroup> buildGroups(List<QaRecord> qaRecords) {
        Set<Integer> knownIndexes = qaRecords.stream()
            .map(QaRecord::questionIndex).collect(Collectors.toSet());
        Map<Integer, QaGroup> groupByIndex = new HashMap<>();
        List<QaGroup> orderedGroups = new ArrayList<>();
        for (QaRecord q : qaRecords) {
            QaGroup target = null;
            if (q.followUp() && q.parentQuestionIndex() != null) {
                int parent = q.parentQuestionIndex();
                if (knownIndexes.contains(parent) && parent < q.questionIndex()) {
                    target = groupByIndex.get(parent);
                } else {
                    log.warn("Questioning Father Indexes Unusual, downgraded to Independent Group: QuestionIndex={}, parentQuestionIndex={}",
                        q.questionIndex(), parent);
                }
            }
            if (target == null) {
                target = new QaGroup(new ArrayList<>());
                orderedGroups.add(target);
            }
            target.records().add(q);
            groupByIndex.put(q.questionIndex(), target);
        }
        return orderedGroups;
    }

    /**
     * (b) A grouping of unbroken units (reserved boundary for failure to restore two points);
     * Adding the next group would be submitted to the current batch more than hours in advance of the batch;
     * Individual groups are allowed to hold one excess batch in excess of the length of the batch, with priority given to ensuring the complete context
     */
    private List<List<QaGroup>> packBatches(List<QaGroup> groups) {
        List<List<QaGroup>> batches = new ArrayList<>();
        List<QaGroup> current = new ArrayList<>();
        int currentSize = 0;
        for (QaGroup group : groups) {
            if (currentSize > 0 && currentSize + group.records().size() > evaluationBatchSize) {
                batches.add(current);
                current = new ArrayList<>();
                currentSize = 0;
            }
            current.add(group);
            currentSize += group.records().size();
        }
        if (!current.isEmpty()) {
            batches.add(current);
        }
        return batches;
    }

    private BatchReportDTO evaluateBatch(ChatClient chatClient, String sessionId,
                                          String resumeContext, String referenceContext,
                                          List<QaRecord> batch) {
        String qaRecords = buildQARecords(batch);
        String systemPrompt = systemPromptTemplate.render();

        Map<String, Object> variables = new HashMap<>();
        variables.put("resumeText", resumeContext);
        variables.put("qaRecords", qaRecords);
        variables.put("referenceContext",
            (referenceContext != null && !referenceContext.isBlank()) ? referenceContext : "None");
        String userPrompt = userPromptTemplate.render(variables);

        String systemPromptWithFormat = systemPrompt + "\n\n" + outputConverter.getFormat();
        try {
            return structuredOutputInvoker.invoke(
                chatClient, systemPromptWithFormat, userPrompt, outputConverter,
                ErrorCode.INTERVIEW_EVALUATION_FAILED, "Batch evaluation failed:", "Batch assessment", log
            );
        } catch (Exception e) {
            log.error("Batch evaluation failed: sessionId={}, batchSize={}, error={}",
                sessionId, batch.size(), ErrorLogSanitizer.summarize(e),
                ErrorLogSanitizer.forLogging(e));
            // Back to empty report, so the merger logic is in zero.
            return null;
        }
    }

    private String buildQARecords(List<QaRecord> batch) {
        StringBuilder sb = new StringBuilder();
        for (QaRecord q : batch) {
            String relation = q.followUp() && q.parentQuestionIndex() != null
                ? String.format(" (follow-up to questionIndex=%d)", q.parentQuestionIndex())
                : "";
            sb.append(String.format("Question questionIndex=%d [%s]%s: %s\n",
                q.questionIndex(), q.category(), relation, q.question()));
            sb.append(String.format("Answer: %s\n\n",
                q.userAnswer() != null ? q.userAnswer() : "(no answer)"));
        }
        return sb.toString();
    }

    /**
     * QuestionIndex visual map returned by model back to original title:
     * - Index is all legal: the index is back to the corresponding position
     * - Distribute when numbered from 1 in batch; returns when the number is equal but no valid index is available
     *   Align batch by position
     * - The rest: the legal index is re-written by the index, the illegal or missing index is downgraded to only 0 points,
     *   No mixing of semi-indexed semi-positions (avoids that the same assessment is consumed or misplaced)
     */
    private List<QuestionEvalDTO> mergeQuestionEvaluations(List<BatchResult> batchResults) {
        List<QuestionEvalDTO> merged = new ArrayList<>();
        for (BatchResult result : batchResults) {
            List<Integer> expectedIndexes = result.questionIndexes();
            List<QuestionEvalDTO> current =
                result.report() != null && result.report().questionEvaluations() != null
                    ? result.report().questionEvaluations()
                    : List.of();

            Map<Integer, QuestionEvalDTO> byIndex = new HashMap<>();
            for (QuestionEvalDTO dto : current) {
                if (dto == null) {
                    continue;
                }
                byIndex.putIfAbsent(dto.questionIndex(), dto);
            }
            boolean countsMatch = current.size() == expectedIndexes.size();
            boolean oneBasedShift = countsMatch
                && isConsistentOneBasedShift(byIndex.keySet(), expectedIndexes);
            boolean positionalFallback = countsMatch && !oneBasedShift
                && expectedIndexes.stream().noneMatch(byIndex::containsKey);

            for (int i = 0; i < expectedIndexes.size(); i++) {
                int originalIndex = expectedIndexes.get(i);
                QuestionEvalDTO dto = positionalFallback
                    ? current.get(i)
                    : byIndex.get(oneBasedShift ? originalIndex + 1 : originalIndex);
                if (dto != null && (dto.score() < 0 || dto.score() > 100)) {
                    dto = new QuestionEvalDTO(originalIndex, 0, "The model returned a score outside the 0–100 range.",
                        dto.referenceAnswer(), dto.keyPoints());
                }
                if (dto != null && dto.questionIndex() != originalIndex) {
                    dto = new QuestionEvalDTO(originalIndex, dto.score(), dto.feedback(),
                        dto.referenceAnswer(), dto.keyPoints());
                }
                merged.add(dto != null ? dto : new QuestionEvalDTO(
                    originalIndex, 0, "No evaluation was returned for this answer.", "", List.of()));
            }
        }
        return merged;
    }

    /**
     * Determines whether returned indexes are numbered for the coherent batch 1-based (each original index +1, and the number is consistent)
     */
    private boolean isConsistentOneBasedShift(Set<Integer> returnedIndexes,
                                              List<Integer> expectedIndexes) {
        Set<Integer> shifted = expectedIndexes.stream()
            .map(i -> i + 1).collect(Collectors.toSet());
        return returnedIndexes.equals(shifted);
    }

    private String mergeOverallFeedback(List<BatchResult> batchResults) {
        String feedback = batchResults.stream()
            .map(BatchResult::report)
            .filter(r -> r != null && r.overallFeedback() != null && !r.overallFeedback().isBlank())
            .map(BatchReportDTO::overallFeedback)
            .collect(Collectors.joining("\n\n"));
        return feedback.isBlank() ? "The interview was subjected to a batch evaluation but did not produce a valid comprehensive assessment." : feedback;
    }

    private List<String> mergeListItems(List<BatchResult> batchResults, boolean strengthsMode) {
        Set<String> merged = new LinkedHashSet<>();
        for (BatchResult result : batchResults) {
            BatchReportDTO report = result.report();
            if (report == null) continue;
            List<String> items = strengthsMode ? report.strengths() : report.improvements();
            if (items == null) continue;
            items.stream()
                .filter(item -> item != null && !item.isBlank())
                .map(String::trim)
                .forEach(merged::add);
        }
        return merged.stream().limit(8).toList();
    }

    private SummaryDTO summarizeBatchResults(
            ChatClient chatClient, String sessionId, String resumeContext, String referenceContext,
            List<QaRecord> qaRecords, List<QuestionEvalDTO> evaluations,
            String fallbackFeedback, List<String> fallbackStrengths, List<String> fallbackImprovements) {
        try {
            String summarySystem = summarySystemPromptTemplate.render();
            Map<String, Object> vars = new HashMap<>();
            vars.put("resumeText", resumeContext);
            vars.put("referenceContext",
                (referenceContext != null && !referenceContext.isBlank()) ? referenceContext : "None");
            vars.put("categorySummary", buildCategorySummary(qaRecords, evaluations));
            vars.put("questionHighlights", buildQuestionHighlights(qaRecords, evaluations));
            vars.put("fallbackOverallFeedback", fallbackFeedback);
            vars.put("fallbackStrengths", String.join("\n", fallbackStrengths));
            vars.put("fallbackImprovements", String.join("\n", fallbackImprovements));
            String summaryUser = summaryUserPromptTemplate.render(vars);

            String systemWithFormat = summarySystem + "\n\n" + summaryOutputConverter.getFormat();
            SummaryDTO dto = structuredOutputInvoker.invoke(
                chatClient, systemWithFormat, summaryUser, summaryOutputConverter,
                ErrorCode.INTERVIEW_EVALUATION_FAILED, "The summary evaluation failed:", "Summary assessment", log
            );

            String feedback = dto != null && dto.overallFeedback() != null && !dto.overallFeedback().isBlank()
                ? dto.overallFeedback() : fallbackFeedback;
            List<String> strengths = sanitizeItems(dto != null ? dto.strengths() : null, fallbackStrengths);
            List<String> improvements = sanitizeItems(dto != null ? dto.improvements() : null, fallbackImprovements);
            return new SummaryDTO(feedback, strengths, improvements);
        } catch (Exception e) {
            log.warn("Second summary assessment failed, downgrade to batch aggregation result: sessionId={}, error={}",
                sessionId, ErrorLogSanitizer.summarize(e), ErrorLogSanitizer.forLogging(e));
            return new SummaryDTO(fallbackFeedback, fallbackStrengths, fallbackImprovements);
        }
    }

    private List<String> sanitizeItems(List<String> primary, List<String> fallback) {
        List<String> source = (primary != null && !primary.isEmpty()) ? primary : fallback;
        if (source == null || source.isEmpty()) return List.of();
        return source.stream()
            .filter(item -> item != null && !item.isBlank())
            .map(String::trim).distinct().limit(8).toList();
    }

    private EvaluationReport buildReport(String sessionId, List<QaRecord> qaRecords,
                                          List<QuestionEvalDTO> evaluations,
                                          String overallFeedback,
                                          List<String> strengths, List<String> improvements) {
        List<QuestionEvaluation> questionDetails = new ArrayList<>();
        List<ReferenceAnswer> referenceAnswers = new ArrayList<>();
        Map<String, List<Integer>> categoryScoresMap = new HashMap<>();

        long answeredCount = qaRecords.stream()
            .filter(q -> q.userAnswer() != null && !q.userAnswer().isBlank())
            .count();

        int evalSize = evaluations != null ? evaluations.size() : 0;

        for (int i = 0; i < qaRecords.size(); i++) {
            QaRecord q = qaRecords.get(i);
            QuestionEvalDTO eval = i < evalSize ? evaluations.get(i) : null;

            boolean hasAnswer = q.userAnswer() != null && !q.userAnswer().isBlank();
            int score = hasAnswer && eval != null ? eval.score() : 0;
            String feedback = eval != null && eval.feedback() != null
                ? eval.feedback() : "The issue did not produce successful feedback from the assessment.";
            String refAnswer = eval != null && eval.referenceAnswer() != null
                ? eval.referenceAnswer() : "";
            List<String> keyPoints = eval != null && eval.keyPoints() != null
                ? eval.keyPoints() : List.of();

            questionDetails.add(new QuestionEvaluation(
                q.questionIndex(), q.question(), q.category(), q.userAnswer(), score, feedback
            ));
            referenceAnswers.add(new ReferenceAnswer(
                q.questionIndex(), q.question(), refAnswer, keyPoints
            ));
            categoryScoresMap.computeIfAbsent(q.category(), k -> new ArrayList<>()).add(score);
        }

        List<CategoryScore> categoryScores = categoryScoresMap.entrySet().stream()
            .map(e -> new CategoryScore(
                e.getKey(),
                (int) e.getValue().stream().mapToInt(Integer::intValue).average().orElse(0),
                e.getValue().size()
            ))
            .collect(Collectors.toList());

        int overallScore = answeredCount == 0 ? 0
            : (int) questionDetails.stream().mapToInt(QuestionEvaluation::score).average().orElse(0);

        return new EvaluationReport(
            sessionId, qaRecords.size(), overallScore, categoryScores, questionDetails,
            overallFeedback,
            strengths != null ? strengths : List.of(),
            improvements != null ? improvements : List.of(),
            referenceAnswers
        );
    }

    private String buildCategorySummary(List<QaRecord> qaRecords, List<QuestionEvalDTO> evaluations) {
        Map<String, List<Integer>> categoryScores = new HashMap<>();
        for (int i = 0; i < qaRecords.size(); i++) {
            QaRecord q = qaRecords.get(i);
            QuestionEvalDTO eval = i < evaluations.size() ? evaluations.get(i) : null;
            int score = 0;
            if (eval != null && q.userAnswer() != null && !q.userAnswer().isBlank()) {
                score = eval.score();
            }
            categoryScores.computeIfAbsent(q.category(), k -> new ArrayList<>()).add(score);
        }
        return categoryScores.entrySet().stream()
            .map(entry -> {
                int avg = (int) entry.getValue().stream().mapToInt(Integer::intValue).average().orElse(0);
                return String.format("- %s: Average score %d, Question Number %d", entry.getKey(), avg, entry.getValue().size());
            })
            .sorted()
            .collect(Collectors.joining("\n"));
    }

    private String buildQuestionHighlights(List<QaRecord> qaRecords, List<QuestionEvalDTO> evaluations) {
        List<String> highlights = new ArrayList<>();
        for (int i = 0; i < qaRecords.size(); i++) {
            QaRecord q = qaRecords.get(i);
            QuestionEvalDTO eval = i < evaluations.size() ? evaluations.get(i) : null;
            int score = eval != null ? eval.score() : 0;
            String feedback = eval != null && eval.feedback() != null ? eval.feedback() : "";
            String shortQ = q.question().length() > 50 ? q.question().substring(0, 50) + "..." : q.question();
            String shortF = feedback.length() > 80 ? feedback.substring(0, 80) + "..." : feedback;
            highlights.add(String.format("- Q%d | %s | Score:%d | Feedback:%s", q.questionIndex() + 1, shortQ, score, shortF));
        }
        return highlights.stream().limit(20).collect(Collectors.joining("\n"));
    }
}
