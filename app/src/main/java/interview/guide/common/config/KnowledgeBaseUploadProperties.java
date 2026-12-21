package interview.guide.common.config;

import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** The knowledge base synchronizes and distributes single examples of uploading links and changes to restart applications. */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "app.knowledge-base-upload")
public class KnowledgeBaseUploadProperties {

  @Min(1)
  private int maxConcurrent = 4;
}
