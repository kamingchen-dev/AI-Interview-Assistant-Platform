package interview.guide.modules.knowledgebase.service;

import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;

/** Assigns source IDs to retrieved excerpts and renders their descriptions. */
final class RagSources {
  private RagSources() {}

  static String context(List<Document> documents) {
    StringBuilder result = new StringBuilder();
    for (int i = 0; i < documents.size(); i++) {
      if (i > 0) {
        result.append("\n\n---\n\n");
      }
      result.append("[S").append(i + 1).append("] Source: ")
          .append(description(documents.get(i))).append("\n")
          .append(documents.get(i).getText());
    }
    return result.toString();
  }

  static String footer(List<Document> documents) {
    if (documents.isEmpty()) {
      return "";
    }
    StringBuilder result = new StringBuilder("\n\n---\n\nSources retrieved for this answer\n\n");
    for (int i = 0; i < documents.size(); i++) {
      result.append("- [S").append(i + 1).append("] ")
          .append(description(documents.get(i))).append("\n");
    }
    return result.toString();
  }

  private static String description(Document document) {
    Map<String, Object> metadata = document.getMetadata();
    String name = text(metadata.get("source_name"));
    String kbId = text(metadata.get("kb_id"));
    StringBuilder result = new StringBuilder(name.isBlank() ? "Knowledge base excerpt" : name);
    if (!kbId.isBlank()) {
      result.append(" (Knowledge base ").append(kbId).append(")");
    }
    String filename = text(metadata.get("source_filename"));
    if (!filename.isBlank()) {
      result.append(", file: ").append(filename);
    }
    Object index = metadata.get("chunk_index");
    Object total = metadata.get("total_chunks");
    if (index instanceof Number n && total instanceof Number count
        && n.intValue() >= 0 && n.intValue() < count.intValue()) {
      result.append(", excerpt ").append(n.intValue() + 1).append("/")
          .append(count.intValue());
    }
    return result.toString();
  }

  private static String text(Object value) {
    if (value == null) {
      return "";
    }
    StringBuilder escaped = new StringBuilder();
    String singleLine = value.toString().replaceAll("[\\p{Cntrl}\\p{Z}\\s]+", " ").trim();
    for (char c : singleLine.toCharArray()) {
      if ("\\`*_{}[]()#+-.!|<>~&".indexOf(c) >= 0) {
        escaped.append('\\');
      }
      escaped.append(c);
    }
    return escaped.toString();
  }
}
