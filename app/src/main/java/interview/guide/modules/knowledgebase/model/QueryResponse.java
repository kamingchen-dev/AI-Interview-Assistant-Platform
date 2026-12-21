package interview.guide.modules.knowledgebase.model;

/**
 * Knowledge bank query response
 */
public record QueryResponse(
    String answer,
    Long knowledgeBaseId,
    String knowledgeBaseName
) {}

