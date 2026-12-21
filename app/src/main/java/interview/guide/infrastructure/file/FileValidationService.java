package interview.guide.infrastructure.file;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.function.Predicate;

/**
 * Document authentication services
 * Provide common document authentication functionality
 */
@Slf4j
@Service
public class FileValidationService {

    /**
     * Authentication of file basic properties (is empty, file size)
     *
     * @param file Upload File
     * @param maxSizeBytes Maximum file size (bytes)
     * @param fileTypeName File type name (for error messages, for example, "CV", "Knowledge Bank")
     */
    public void validateFile(MultipartFile file, long maxSizeBytes, String fileTypeName) {
        if (file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                String.format("Please select the one to upload.%sDocumentation", fileTypeName));
        }

        if (file.getSize() > maxSizeBytes) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "File size exceeded limit");
        }
    }

    /**
     * Authentication file type (based on MIME type)
     *
     * @param contentType Mimetype of files
     * @param allowedTypes Allowed list of mimetypes (support partial matching, for example "pdf" matches "application/pdf")
     * @param errorMessage Error message on authentication failed
     */
    public void validateContentTypeByList(String contentType, List<String> allowedTypes, String errorMessage) {
        if (!isAllowedType(contentType, allowedTypes)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                errorMessage != null ? errorMessage : "Unsupported file type: " + contentType);
        }
    }

    /**
     * Validate file type (based on mimetype and file extension)
     *
     * @param contentType Mimetype of files
     * @param fileName Filename (for extension check)
     * @param mimeTypeChecker MIME Type Checker
     * @param extensionChecker File Extension Checker
     * @param errorMessage Error message on authentication failed
     */
    public void validateContentType(String contentType, String fileName,
                                   Predicate<String> mimeTypeChecker,
                                   Predicate<String> extensionChecker,
                                   String errorMessage) {
        // Check mimetypes first.
        if (mimeTypeChecker.test(contentType)) {
            return;
        }

        // Check file extensions if mimetype does not support
        if (fileName != null && extensionChecker.test(fileName)) {
            return;
        }

        throw new BusinessException(ErrorCode.BAD_REQUEST,
            errorMessage != null ? errorMessage : "Unsupported file type: " + contentType);
    }

    /**
     * Check if file type is in the list allowed
     */
    private boolean isAllowedType(String contentType, List<String> allowedTypes) {
        if (contentType == null || allowedTypes == null || allowedTypes.isEmpty()) {
            return false;
        }

        String lowerContentType = contentType.toLowerCase();
        return allowedTypes.stream()
            .anyMatch(allowed -> {
                String lowerAllowed = allowed.toLowerCase();
                return lowerContentType.contains(lowerAllowed) || lowerAllowed.contains(lowerContentType);
            });
    }

    /**
     * Check whether file extensions are Markdown formatted
     */
    public boolean isMarkdownExtension(String fileName) {
        if (fileName == null) {
            return false;
        }

        String lowerFileName = fileName.toLowerCase();
        return lowerFileName.endsWith(".md") ||
               lowerFileName.endsWith(".markdown") ||
               lowerFileName.endsWith(".mdown");
    }

    /**
     * Check whether the mimetype is a format that is supported by the knowledge base
     */
    public boolean isKnowledgeBaseMimeType(String contentType) {
        if (contentType == null) {
            return false;
        }

        String lowerContentType = contentType.toLowerCase();
        return lowerContentType.contains("pdf") ||
               lowerContentType.contains("msword") ||
               lowerContentType.contains("wordprocessingml") ||
               lowerContentType.contains("text/plain") ||
               lowerContentType.contains("text/markdown") ||
               lowerContentType.contains("text/x-markdown") ||
               lowerContentType.contains("text/x-web-markdown") ||
               lowerContentType.contains("application/rtf");
    }
}

