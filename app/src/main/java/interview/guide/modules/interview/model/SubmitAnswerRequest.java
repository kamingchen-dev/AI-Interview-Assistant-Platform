package interview.guide.modules.interview.model;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Request for answers
 */
public record SubmitAnswerRequest(
    @NotBlank(message = "Session ID cannot be empty")
    String sessionId,

    @NotNull(message = "Problem index cannot be empty")
    @Min(value = 0, message = "Problem index is invalid")
    Integer questionIndex,

    @NotBlank(message = "The answer is not empty.")
    String answer
) {}
