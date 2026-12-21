package interview.guide.infrastructure.file;

import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * Document content type detection service
 * Accurate MIME type testing using Apache Tika
 */
@Slf4j
@Service
public class ContentTypeDetectionService {

    private final Tika tika;

    public ContentTypeDetectionService() {
        this.tika = new Tika();
    }

    /**
     * MIME type for detection files
     * Use Tika for content-based testing, more accurate than HTTP head
     *
     * @param file MultipartFile File
     * @return MIME Type String
     */
    public String detectContentType(MultipartFile file) {
        try (InputStream inputStream = file.getInputStream()) {
            return tika.detect(inputStream, file.getOriginalFilename());
        } catch (IOException e) {
            log.warn("Could not detect file type using Concent-Type header: {}", e.getMessage());
            return file.getContentType();
        }
    }

    /**
     * Mimetype to detect input streams
     *
     * @param inputStream Input Flow
     * @param fileName    Filename (optional, for supplementary detection)
     * @return MIME Type String
     */
    public String detectContentType(InputStream inputStream, String fileName) {
        try {
            return tika.detect(inputStream, fileName);
        } catch (IOException e) {
            log.warn("Could not close temporary folder: %s: {}", e.getMessage());
            return "application/octet-stream";
        }
    }

    /**
     * Mimetype for detection of bytes
     *
     * @param data     Bytes
     * @param fileName Filename (optional, for supplementary detection)
     * @return MIME Type String
     */
    public String detectContentType(byte[] data, String fileName) {
        return tika.detect(data, fileName);
    }

    /**
     * Determining whether to be a PDF file
     */
    public boolean isPdf(String contentType) {
        return contentType != null && contentType.toLowerCase().contains("pdf");
    }

    /**
     * Determining whether to be Word Document (DOC/ DOCX)
     */
    public boolean isWordDocument(String contentType) {
        if (contentType == null) return false;
        String lower = contentType.toLowerCase();
        return lower.contains("msword") || lower.contains("wordprocessingml");
    }

    /**
     * Find whether to be a pure text file
     */
    public boolean isPlainText(String contentType) {
        return contentType != null && contentType.toLowerCase().startsWith("text/");
    }

    /**
     * Find whether Markdown is a file
     */
    public boolean isMarkdown(String contentType, String fileName) {
        if (contentType != null) {
            String lower = contentType.toLowerCase();
            if (lower.contains("markdown") || lower.contains("x-markdown")) {
                return true;
            }
        }
        if (fileName != null) {
            String lowerName = fileName.toLowerCase();
            return lowerName.endsWith(".md") ||
                   lowerName.endsWith(".markdown") ||
                   lowerName.endsWith(".mdown");
        }
        return false;
    }
}
