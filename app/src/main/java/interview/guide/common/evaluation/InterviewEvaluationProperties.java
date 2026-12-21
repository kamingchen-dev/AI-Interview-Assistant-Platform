package interview.guide.common.evaluation;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.interview.evaluation")
public class InterviewEvaluationProperties {

    private int batchSize = 8;
    /**
     * The batch fails and the total switch is double-tested in question and answer group; the shutdown is the resumption of the whole demotion.
     */
    private boolean fallbackSplitEnabled = true;
    /**
     * The additional model shared in one assessment is budgeted for (Batch re-testing only, not first and second round aggregation).
     */
    private int fallbackMaxExtraCalls = 6;
    /**
     * The number of small groups that can be split in two; less than this value is irreducible (try the whole paragraph again).
     */
    private int fallbackMinGroups = 2;
    private String systemPromptPath = "classpath:prompts/interview-evaluation-system.st";
    private String userPromptPath = "classpath:prompts/interview-evaluation-user.st";
    private String summarySystemPromptPath = "classpath:prompts/interview-evaluation-summary-system.st";
    private String summaryUserPromptPath = "classpath:prompts/interview-evaluation-summary-user.st";
}
