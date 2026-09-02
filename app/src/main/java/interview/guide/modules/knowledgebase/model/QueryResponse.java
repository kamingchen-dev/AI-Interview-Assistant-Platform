package interview.guide.modules.knowledgebase.model;


public record QueryResponse(
    String answer,
    Long knowledgeBaseId,
    String knowledgeBaseName
) {}

