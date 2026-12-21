package interview.guide.modules.knowledgebase.service;

import interview.guide.infrastructure.file.ContentTypeDetectionService;
import interview.guide.infrastructure.file.DocumentParseService;
import interview.guide.infrastructure.file.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Knowledge-base resolution services
 * Delegation to Common DocumentParseService
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseParseService {

    private final DocumentParseService documentParseService;
    private final ContentTypeDetectionService contentTypeDetectionService;
    private final FileStorageService storageService;

    /**
     * Parsing upload knowledge base files, extracting text content
     *
     * @param file Uploaded files (support to PDF, DOCX, DOC, TXT, MD, etc.)
     * @return Text contents extracted
     */
    public String parseContent(MultipartFile file) {
        log.info("Start parsing knowledge base files: {}", file.getOriginalFilename());
        return documentParseService.parseContent(file);
    }

    /**
     * Resolve the contents of the file in the byte array
     *
     * @param fileBytes File Byte Array
     * @param fileName  Original filename (for log)
     * @return Text contents extracted
     */
    public String parseContent(byte[] fileBytes, String fileName) {
        log.info("Starts parsing knowledge base files (bytes): {}", fileName);
        return documentParseService.parseContent(fileBytes, fileName);
    }

    /**
     * Download files from storage and parse content
     *
     * @param storageKey       Storage Keys
     * @param originalFilename Original filename
     * @return Text contents extracted
     */
    public String downloadAndParseContent(String storageKey, String originalFilename) {
        log.info("Download and parsing knowledge base files from storage: {}", originalFilename);
        return documentParseService.downloadAndParseContent(storageService, storageKey, originalFilename);
    }

    /**
     * Mimetype for detection files
     */
    public String detectContentType(MultipartFile file) {
        return contentTypeDetectionService.detectContentType(file);
    }
}
