package interview.guide.modules.knowledgebase.service;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.knowledge-base")
public class KnowledgeBaseProperties {

  private long maxFileSizeBytes = 50 * 1024 * 1024;
}
