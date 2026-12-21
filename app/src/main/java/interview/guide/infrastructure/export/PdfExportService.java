package interview.guide.infrastructure.export;

import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfOutline;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.navigation.PdfStringDestination;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.font.FontProvider;
import com.itextpdf.layout.font.selectorstrategy.BestMatchFontSelectorStrategy.BestMatchFontSelectorStrategyFactory;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.modules.interview.model.InterviewAnswerEntity;
import interview.guide.modules.interview.model.InterviewSessionEntity;
import interview.guide.modules.interview.model.ResumeAnalysisResponse;
import interview.guide.modules.resume.model.ResumeEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/**
 * PDF Export Service
 * PDF Export Service for resume analysis and interview reports
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PdfExportService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DeviceRgb HEADER_COLOR = new DeviceRgb(41, 128, 185);
    private static final DeviceRgb SECTION_COLOR = new DeviceRgb(52, 73, 94);
    private static final String QUESTIONS_DESTINATION = "interview-questions";

    private final ObjectMapper objectMapper;

    /**
     * Use the Chinese font and provide embedded regression fonts for missing rim numbers, etc.
     */
    private void configureFonts(Document document) {
        FontProvider fontProvider = new FontProvider();
        fontProvider.setFontSelectorStrategyFactory(new BestMatchFontSelectorStrategyFactory());
        registerFont(fontProvider, "fonts/ZhuqueFangsong-Regular.ttf", "report-cjk");
        registerFont(fontProvider, "fonts/NotoSansSymbols-Regular.ttf", "report-symbols");
        document.setFontProvider(fontProvider);
        document.setFontFamily("report-cjk", "report-symbols");
    }

    private void registerFont(FontProvider fontProvider, String resource, String alias) {
        try (var fontStream = getClass().getClassLoader().getResourceAsStream(resource)) {
            if (fontStream != null) {
                if (!fontProvider.getFontSet().addFont(
                        fontStream.readAllBytes(), PdfEncodings.IDENTITY_H, alias)) {
                    throw new BusinessException(ErrorCode.EXPORT_PDF_FAILED, "Font file is invalid. Please contact the administrator.");
                }
                log.debug("Use embedded fonts from the project: {}", resource);
                return;
            }

            log.error("No font file found: {}", resource);
            throw new BusinessException(ErrorCode.EXPORT_PDF_FAILED, "Font file missing, please contact the administrator");

        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Could not close temporary folder: %s: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.EXPORT_PDF_FAILED, "Synchronising folder failed: %s: %s: " + e.getMessage());
        }
    }

    /**
     * Cleaning the characters in the text that may cause font problems
     */
    private String sanitizeText(String text) {
        if (text == null) return "";
        // Remove special characters that may cause problems (e. g. emoji)
        return text.replaceAll("[\\p{So}\\p{Cs}]", "").trim();
    }

    /**
     * Export curriculum analysis as PDF
     */
    public byte[] exportResumeAnalysis(ResumeEntity resume, ResumeAnalysisResponse analysis) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(baos);
        PdfDocument pdfDoc = new PdfDocument(writer);
        Document document = new Document(pdfDoc);

        // Use Chinese-end font
        configureFonts(document);

        // Title
        Paragraph title = new Paragraph("Resume Analysis Report")
            .setFontSize(24)
            .setBold()
            .setTextAlignment(TextAlignment.CENTER)
            .setFontColor(HEADER_COLOR);
        document.add(title);

        // Basic information
        document.add(new Paragraph("\n"));
        document.add(createSectionTitle("Basic information"));
        document.add(new Paragraph("Filename: " + resume.getOriginalFilename()));
        document.add(new Paragraph("Upload time: " +
            (resume.getUploadedAt() != null ? DATE_FORMAT.format(resume.getUploadedAt()) : "Unknown")));

        // Total
        document.add(new Paragraph("\n"));
        document.add(createSectionTitle("Overall rating"));
        Paragraph scoreP = new Paragraph("Total: " + analysis.overallScore() + " / 100")
            .setFontSize(18)
            .setBold()
            .setFontColor(getScoreColor(analysis.overallScore()));
        document.add(scoreP);

        // Ratings per dimension
        if (analysis.scoreDetail() != null) {
            document.add(new Paragraph("\n"));
            document.add(createSectionTitle("Ratings per dimension"));

            Table scoreTable = new Table(UnitValue.createPercentArray(new float[]{2, 1}))
                .useAllAvailableWidth();
            addScoreRow(scoreTable, "Project experience", analysis.scoreDetail().projectScore(), 40);
            addScoreRow(scoreTable, "Skills Match", analysis.scoreDetail().skillMatchScore(), 20);
            addScoreRow(scoreTable, "Content integrity", analysis.scoreDetail().contentScore(), 15);
            addScoreRow(scoreTable, "Structure clarity", analysis.scoreDetail().structureScore(), 15);
            addScoreRow(scoreTable, "Expression of professionalism", analysis.scoreDetail().expressionScore(), 10);
            document.add(scoreTable);
        }

        // Summary of curricula vitae
        if (analysis.summary() != null) {
            document.add(new Paragraph("\n"));
            document.add(createSectionTitle("Summary of curricula vitae"));
            document.add(new Paragraph(sanitizeText(analysis.summary())));
        }

        // Bright spot of advantage
        if (analysis.strengths() != null && !analysis.strengths().isEmpty()) {
            document.add(new Paragraph("\n"));
            document.add(createSectionTitle("Bright spot of advantage"));
            for (String strength : analysis.strengths()) {
                document.add(new Paragraph("• " + sanitizeText(strength)));
            }
        }

        // Suggestions
        if (analysis.suggestions() != null && !analysis.suggestions().isEmpty()) {
            document.add(new Paragraph("\n"));
            document.add(createSectionTitle("Suggestions"));
            for (ResumeAnalysisResponse.Suggestion suggestion : analysis.suggestions()) {
                document.add(new Paragraph("【" + suggestion.priority() + "】" + sanitizeText(suggestion.category()))
                    .setBold());
                document.add(new Paragraph("Question: " + sanitizeText(suggestion.issue())));
                document.add(new Paragraph("Recommendations: " + sanitizeText(suggestion.recommendation())));
                document.add(new Paragraph("\n"));
            }
        }

        document.close();
        return baos.toByteArray();
    }

    /**
     * Export interview report as PDF
     */
    public byte[] exportInterviewReport(InterviewSessionEntity session) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(baos);
        PdfDocument pdfDoc = new PdfDocument(writer);
        Document document = new Document(pdfDoc);

        // Use Chinese-end font
        configureFonts(document);

        // Title
        Paragraph title = new Paragraph("Mock Interview Report")
            .setFontSize(24)
            .setBold()
            .setTextAlignment(TextAlignment.CENTER)
            .setFontColor(HEADER_COLOR);
        document.add(title);

        // Basic information
        document.add(new Paragraph("\n"));
        document.add(createSectionTitle("Interview information"));
        document.add(new Paragraph("Session ID: " + session.getSessionId()));
        document.add(new Paragraph("Number of questions: " + session.getTotalQuestions()));
        document.add(new Paragraph("Interview status: " + getStatusText(session.getStatus())));
        document.add(new Paragraph("Created: " +
            (session.getCreatedAt() != null ? DATE_FORMAT.format(session.getCreatedAt()) : "Unknown")));
        if (session.getCompletedAt() != null) {
            document.add(new Paragraph("Completion: " + DATE_FORMAT.format(session.getCompletedAt())));
        }

        // Total
        if (session.getOverallScore() != null) {
            document.add(new Paragraph("\n"));
            document.add(createSectionTitle("Overall rating"));
            Paragraph scoreP = new Paragraph("Total: " + session.getOverallScore() + " / 100")
                .setFontSize(18)
                .setBold()
                .setFontColor(getScoreColor(session.getOverallScore()));
            document.add(scoreP);
        }

        // Overall evaluation
        if (session.getOverallFeedback() != null) {
            document.add(new Paragraph("\n"));
            document.add(createSectionTitle("Overall evaluation"));
            document.add(new Paragraph(sanitizeText(session.getOverallFeedback())));
        }

        // Strengths
        if (session.getStrengthsJson() != null) {
            try {
                List<String> strengths = objectMapper.readValue(session.getStrengthsJson(),
                        new TypeReference<>() {
                        });
                if (!strengths.isEmpty()) {
                    document.add(new Paragraph("\n"));
                    document.add(createSectionTitle("Showing the advantage."));
                    for (String s : strengths) {
                        document.add(new Paragraph("• " + sanitizeText(s)));
                    }
                }
            } catch (Exception e) {
                log.error("Failed to parse advantage JSON: sessionId={}", session.getSessionId(), e);
            }
        }

        // Suggestions
        if (session.getImprovementsJson() != null) {
            try {
                List<String> improvements = objectMapper.readValue(session.getImprovementsJson(),
                        new TypeReference<>() {
                        });
                if (!improvements.isEmpty()) {
                    document.add(new Paragraph("\n"));
                    document.add(createSectionTitle("Suggestions"));
                    for (String s : improvements) {
                        document.add(new Paragraph("• " + sanitizeText(s)));
                    }
                }
            } catch (Exception e) {
                log.error("Failed to interpret the improvement proposal JSON: sessionId={}", session.getSessionId(), e);
            }
        }

        // Questions and answers
        List<InterviewAnswerEntity> answers = session.getAnswers();
        if (answers != null && !answers.isEmpty()) {
            PdfOutline questions = pdfDoc.getOutlines(false).addOutline("Questions and answers");
            questions.addDestination(new PdfStringDestination(QUESTIONS_DESTINATION));
            questions.setOpen(true);
            pdfDoc.getCatalog().setPageMode(PdfName.UseOutlines);
            document.add(new Paragraph("\n"));
            document.add(createSectionTitle("Questions and answers").setDestination(QUESTIONS_DESTINATION));
            int bookmarkIndex = 0;

            for (InterviewAnswerEntity answer : answers.stream()
                .sorted(Comparator.comparingInt(InterviewAnswerEntity::getQuestionIndex)).toList()) {
                String destination = "interview-question-" + bookmarkIndex++;
                questions.addOutline(questionBookmarkTitle(answer))
                    .addDestination(new PdfStringDestination(destination));
                document.add(new Paragraph("\n"));
                document.add(new Paragraph("Question " + (answer.getQuestionIndex() + 1) +
                    " [" + (answer.getCategory() != null ? answer.getCategory() : "General") + "]")
                    .setBold()
                    .setFontSize(12)
                    .setKeepWithNext(true)
                    .setDestination(destination));
                document.add(new Paragraph("Q: " + sanitizeText(answer.getQuestion())));
                document.add(new Paragraph("A: " + sanitizeText(answer.getUserAnswer() != null ? answer.getUserAnswer() : "No answer")));
                document.add(new Paragraph("Score: " + answer.getScore() + "/100")
                    .setFontColor(getScoreColor(answer.getScore())));
                if (answer.getFeedback() != null) {
                    document.add(new Paragraph("Evaluation: " + sanitizeText(answer.getFeedback()))
                        .setItalic());
                }
                if (answer.getReferenceAnswer() != null) {
                    document.add(new Paragraph("Reference: " + sanitizeText(answer.getReferenceAnswer()))
                        .setFontColor(new DeviceRgb(39, 174, 96)));
                }
            }
        }

        document.close();
        return baos.toByteArray();
    }

  private String questionBookmarkTitle(InterviewAnswerEntity answer) {
    String number = "Question " + (answer.getQuestionIndex() + 1);
    String question = answer.getQuestion() == null ? ""
        : answer.getQuestion().replaceAll("(?U)\\s+", " ").trim();
    return question.isEmpty() ? number : number + ": " + question;
  }

    private Paragraph createSectionTitle(String title) {
        return new Paragraph(title)
            .setFontSize(14)
            .setBold()
            .setFontColor(SECTION_COLOR)
            .setMarginTop(10);
    }

    private void addScoreRow(Table table, String dimension, int score, int maxScore) {
        table.addCell(new Cell().add(new Paragraph(dimension)));
        table.addCell(new Cell().add(new Paragraph(score + " / " + maxScore)
            .setFontColor(getScoreColor(score * 100 / maxScore))));
    }

    private DeviceRgb getScoreColor(int score) {
        if (score >= 80) return new DeviceRgb(39, 174, 96);   // Green
        if (score >= 60) return new DeviceRgb(241, 196, 15);  // Yellow
        return new DeviceRgb(231, 76, 60);                    // Red
    }

    private String getStatusText(InterviewSessionEntity.SessionStatus status) {
        return switch (status) {
            case CREATED -> "Created";
            case IN_PROGRESS -> "In Progress";
            case COMPLETED -> "Complete";
            case EVALUATED -> "Assessed";
        };
    }
}
