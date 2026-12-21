package interview.guide.infrastructure.file;

import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

/**
 * Text cleaning service
 * Provide uniform text-content cleansing and standardization
 */
@Service
public class TextCleaningService {

    // = = = = = = pre-enacted regular expression (performance optimization)==========

    /**
     * Photo file line: image123.png
     * Line matching, prevent the missing of file name string from text
     */
    private static final Pattern IMAGE_FILENAME_LINE =
            Pattern.compile("(?m)^image\\d+\\.(png|jpe?g|gif|bmp|webp)\\s*$");

    /**
     * HTTP/HTTPS Photo Link
     * Support URL query parameters, case sensitive
     */
    private static final Pattern IMAGE_URL =
            Pattern.compile("https?://\\S+?\\.(png|jpe?g|gif|bmp|webp)(\\?\\S*)?", Pattern.CASE_INSENSITIVE);

    /**
     * File protocol URL (Tika PDF temporary file path, etc.)
     */
    private static final Pattern FILE_URL =
            Pattern.compile("file:(//)?\\S+", Pattern.CASE_INSENSITIVE);

    /**
     * Separator line:----,--,--, ***, ===
     * Line matching, at least 3 consecutive symbols
     */
    private static final Pattern SEPARATOR_LINE =
            Pattern.compile("(?m)^\\s*[-_*=]{3,}\\s*$");

    /**
     * Control Character (Unseeable Character)
     * Keep line breaks \n (0x0A) and tabs \t (0x09)
     */
    private static final Pattern CONTROL_CHARS =
            Pattern.compile("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]");

    /**
     * HTML Label
     */
    private static final Pattern HTML_TAGS =
            Pattern.compile("<[^>]+>");

    /**
     * Cleaning and regularizing text content
     *
     * <p>Semantic filter (CV scenes):</p>
     * <ul>
     *   <li>Remove Control Character</li>
     *   <li>Remove image filename (line matching)</li>
     *   <li>Remove Picture Link</li>
     *   <li>Remove File Protocol Path</li>
     *   <li>Remove symbol separator</li>
     * </ul>
     *
     * <p>Format cleanup:</p>
     * <ul>
     *   <li>Regular Line Wrap</li>
     *   <li>Remove line tail spaces and keep empty lines (maintain paragraph structure)</li>
     *   <li>Compressed consecutive empty lines (up to 2 line breaks retained)</li>
     * </ul>
     *
     * <p>As the "Insurance Layer" before RAG/AI analysis, ensure text quality</p>
     *
     * @param text Original Text
     * @return Clean Text
     */
    public String cleanText(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }

        String t = text;

        // == sync, corrected by elderman == ==========
        t = CONTROL_CHARS.matcher(t).replaceAll("");
        t = IMAGE_FILENAME_LINE.matcher(t).replaceAll("");
        t = IMAGE_URL.matcher(t).replaceAll("");
        t = FILE_URL.matcher(t).replaceAll("");
        t = SEPARATOR_LINE.matcher(t).replaceAll("");

        // == sync, corrected by elderman == ==========
        // Uniform line breaks
        t = t.replace("\r\n", "\n").replace("\r", "\n");

        // Remove endspaces and tabs and keep empty lines (maintain paragraph structure)
        t = t.replaceAll("(?m)[ \t]+$", "");

        // Compressed consecutive empty lines: keep up to 2 line breaks (i. e. one empty line)
        t = t.replaceAll("\\n{3,}", "\n\n");

        return t.strip();
    }

    /**
     * Clear text and limit maximum length
     *
     * @param text      Original Text
     * @param maxLength Maximum length
     * @return Cleaned text (possibly cut)
     */
    public String cleanTextWithLimit(String text, int maxLength) {
        String cleaned = cleanText(text);
        if (cleaned.length() > maxLength) {
            return cleaned.substring(0, maxLength);
        }
        return cleaned;
    }

    /**
     * Clear text and remove all line breaks (to spaces)
     * For scenarios that require a one-line display
     *
     * @param text Original Text
     * @return Single Text
     */
    public String cleanToSingleLine(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }

        return text
            .replaceAll("[\\r\\n]+", " ")
            .replaceAll("\\s+", " ")
            .strip();
    }

    /**
     * Remove HTML tags and common HTML entities
     *
     * @param text Text that may contain HTML
     * @return Plain Text
     */
    public String stripHtml(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }

        return HTML_TAGS.matcher(text).replaceAll(" ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replaceAll("\\s+", " ")
            .strip();
    }
}
