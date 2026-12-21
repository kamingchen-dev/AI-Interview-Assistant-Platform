package interview.guide.modules.knowledgebase.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Knowledge Bank query request
 */
public record QueryRequest(
    @NotEmpty(message = "Select at least one knowledge base")
    List<Long> knowledgeBaseIds,  // Support multiple knowledge bases

    @NotBlank(message = "The problem is not empty.")
    String question
) {
    /**
     * Compatible knowledge base query (backward compatibility)
     */
    public QueryRequest(Long knowledgeBaseId, String question) {
        this(List.of(knowledgeBaseId), question);
    }
}

