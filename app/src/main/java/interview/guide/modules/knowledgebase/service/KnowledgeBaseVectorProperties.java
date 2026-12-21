package interview.guide.modules.knowledgebase.service;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;

/**
 * The knowledge base is configured to quantify the policy of Chunk.
 *
 * <p>Exposure only to the Spring AI 2.0 TokenTextSplitter raw support parameters, not to create overlap capabilities;
 * The development of a custom overlapping blocker is determined by the boundary question evaluation (P1-03 recording conclusions).
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "app.ai.rag.vectorization")
public class KnowledgeBaseVectorProperties {

  /**
   * Blocker type, currently only supports token.
   */
  @NotBlank(message = "Slister, you can't be empty.")
  @Pattern(regexp = "token", message = "Stritter currently only supports token")
  private String splitter = "token";

  /**
   * Number of tokens per target.
   */
  @Min(value = 1, message = "kunkSize must be greater than 0")
  private int chunkSize = 800;

  /**
   * Allows you to return to the smallest character position of the boundary at the point; not the threshold for the automatic consolidation of short blocks.
   */
  @Min(value = 1, message = "MinChunkSizeChhars must be greater than 0")
  private int minChunkSizeChars = 350;

  /**
   * A block with a character length not exceeding that value is not involved in Embeding.
   */
  @Min(value = 0, message = "MinChunkLengthToEmbed cannot be negative")
  private int minChunkLengthToEmbed = 5;

  /**
   * The maximum number of blocks in a single document, which exceeds the cutout.
   */
  @Min(value = 1, message = "MaxNumChunks must be greater than 0")
  private int maxNumChunks = 10000;

  /**
   * Whether to keep the internal segments for breaks; the blocker still clears the opening and end of the segments.
   */
  private boolean keepSeparator = true;

  /**
   * The end of the sentence is grouped with single inverse slashes and n in the normal YAML mark for line breaks.
   */
  @NotEmpty(message = "Cannot be empty.")
  private List<String> punctuationMarks = List.of(".", "?", "!", "\\n", "。", "？", "！", "；");

  /**
   * Policy version of the identifier, writing vector metadata and the knowledge base configuration snapshot to check the mix.
   */
  @NotBlank(message = "StrategyVersion cannot be empty.")
  private String strategyVersion = "token-v2";

  /**
   * The fractions used in the production are constructed as currently configured and the entrance must be reused when tested and run.
   */
  public TextSplitter createTextSplitter() {
    return TokenTextSplitter.builder()
        .withChunkSize(chunkSize)
        .withMinChunkSizeChars(minChunkSizeChars)
        .withMinChunkLengthToEmbed(minChunkLengthToEmbed)
        .withMaxNumChunks(maxNumChunks)
        .withKeepSeparator(keepSeparator)
        .withPunctuationMarks(toPunctuationCharacters())
        .build();
  }

  /**
   * YAML Normal Markers and Environmental Variables are specified by single inverted bar plus n; they are compatible with the old double inverted slash.
   * Unsupported multi-character entries must fail to create an erroneous boundary silently.
   */
  public List<Character> toPunctuationCharacters() {
    if (punctuationMarks == null || punctuationMarks.isEmpty()) {
      throw new IllegalArgumentException("Cannot be empty.");
    }
    List<Character> characters = new ArrayList<>();
    for (String mark : punctuationMarks) {
      if ("\\n".equals(mark) || "\\\\n".equals(mark) || "\n".equals(mark)) {
        characters.add('\n');
      } else if (mark != null && mark.length() == 1
          && !Character.isSurrogate(mark.charAt(0))
          && !Character.isWhitespace(mark.charAt(0))) {
        characters.add(mark.charAt(0));
      } else {
        throw new IllegalArgumentException("Only single character labels or explicit line breaks are supported for the presentation marks");
      }
    }
    return List.copyOf(characters);
  }

  /** The valid separator is written in the snapshot at the same time as the original configuration. The true LF is shown in JSON as a transliteration. */
  public List<String> getEffectivePunctuationMarks() {
    return toPunctuationCharacters().stream().map(String::valueOf).toList();
  }

  @JsonIgnore
  @AssertTrue(message = "Punctation Marks contains empty or unsupported multi-character separator")
  public boolean isPunctuationMarksValid() {
    try {
      toPunctuationCharacters();
      return true;
    } catch (IllegalArgumentException e) {
      return false;
    }
  }
}
