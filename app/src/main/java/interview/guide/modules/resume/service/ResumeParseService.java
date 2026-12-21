package interview.guide.modules.resume.service;

import interview.guide.infrastructure.file.ContentTypeDetectionService;
import interview.guide.infrastructure.file.DocumentParseService;
import interview.guide.infrastructure.file.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * CV Parsing Service
 * Delegation to Common DocumentParseService
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeParseService {

    private final DocumentParseService documentParseService;
    private final ContentTypeDetectionService contentTypeDetectionService;
    private final FileStorageService storageService;

    /**
     * Parsing uploaded curriculum vitae files, extracting text
     *
     * @param file Uploaded files (support to PDF, DOCX, DOC, TXT, MD, etc.)
     * @return Text contents extracted
     */
    public String parseResume(MultipartFile file) {
        log.info("Start dissecting curriculum vitae: {}", file.getOriginalFilename());
        return documentParseService.parseContent(file);
    }

    /**
     * Parsing biographical files in byte array form
     *
     * @param fileBytes File Byte Array
     * @param fileName  Original filename (for log)
     * @return Text contents extracted
     */
    public String parseResume(byte[] fileBytes, String fileName) {
        log.info("Start parsing the curriculum vitae file (bytes): {}", fileName);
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
        log.info("Download and parse curriculum vitae files from storage: {}", originalFilename);
        return documentParseService.downloadAndParseContent(storageService, storageKey, originalFilename);
    }

    /**
     * Mimetype for detection files
     */
    public String detectContentType(MultipartFile file) {
        return contentTypeDetectionService.detectContentType(file);
    }
}
