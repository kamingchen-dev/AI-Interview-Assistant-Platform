package interview.guide.common.async.recovery;

import interview.guide.common.async.AsyncTaskRecoveryProperties;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * The knowledge base is reconfigured to a quantitatively stuck task.
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "app.async.recovery.vectorize")
public class VectorizeRecoveryProperties extends AsyncTaskRecoveryProperties {
}
