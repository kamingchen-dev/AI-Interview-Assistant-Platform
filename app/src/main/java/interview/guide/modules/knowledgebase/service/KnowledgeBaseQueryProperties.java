package interview.guide.modules.knowledgebase.service;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.ai.rag")
public class KnowledgeBaseQueryProperties {

    private Rewrite rewrite = new Rewrite();
    private Search search = new Search();
    private History history = new History();
    private int streamProbeCharacters = 120;
    private int maxRewriteHistoryCharacters = 200;
    private String systemPromptPath = "classpath:prompts/knowledgebase-query-system.st";
    private String userPromptPath = "classpath:prompts/knowledgebase-query-user.st";
    private String rewritePromptPath = "classpath:prompts/knowledgebase-query-rewrite.st";

    @Data
    public static class Rewrite {
        private boolean enabled = true;
    }

    @Data
    public static class Search {
        private int shortQueryMaxLength = 4;
        private int mediumQueryMaxLength = 12;
        private int topKShort = 5;
        private int topKMedium = 10;
        private int topKLong = 15;
        private double minScoreShort = 0.32;
        private double minScoreDefault = 0.28;
        private int fallbackCandidateMultiplier = 3;
    }

    @Data
    public static class History {
        private boolean enabled = true;
        private int maxMessages = 10;
    }
}
