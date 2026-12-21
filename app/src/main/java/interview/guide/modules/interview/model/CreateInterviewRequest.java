package interview.guide.modules.interview.model;

import interview.guide.modules.interview.skill.InterviewSkillService.CategoryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

/**
 * Create interview session request
 */
public record CreateInterviewRequest(
    String resumeText,      // Text of curriculum vitae (optional, generic interview without CV)

    @Min(value = 3, message = "Minimum number of topics")
    @Max(value = 20, message = "Up to 20 questions")
    int questionCount,      // Number of interviews (3-20)

    Long resumeId,          // CV ID (optional, not transmitted without CV)

    Boolean forceCreate,    // Whether to force creation of new sessions (neglect unfinished sessions), default to False

    String llmProvider,     // LLM Provider

    @NotBlank(message = "The subject of the interview is not empty.")
    String skillId,         // Interview subject ID (e. g. java-backend, frontend, countom etc.)

    String difficulty,      // Difficulty level: junior / mid/ Senior

    List<CategoryDTO> customCategories,   // Customised categories of interviews (JD resolution results)

    String jdText,                         // JD Original (as a basis for the question at the custom interview)

    String requestId                       // Create request strategize, repeat the same session when refreshing/retrying
) {}
