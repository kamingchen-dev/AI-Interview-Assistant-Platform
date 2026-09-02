package interview.guide.infrastructure.file;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.document-parsing")
public class DocumentParsingProperties {

  private int maxExtractedCharacters = 5 * 1024 * 1024;
  private boolean sortPdfTextByPosition = true;
}
