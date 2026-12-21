package interview.guide.common.async.recovery;

import interview.guide.common.async.AsyncTaskRecoveryProperties;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Reconfigured with CV analysis stuck to the task.
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "app.async.recovery.resume-analyze")
public class ResumeAnalysisRecoveryProperties extends AsyncTaskRecoveryProperties {
}
