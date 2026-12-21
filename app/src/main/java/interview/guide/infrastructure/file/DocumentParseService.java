package interview.guide.infrastructure.file;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.log.ErrorLogSanitizer;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.exception.TikaException;
import org.apache.tika.extractor.EmbeddedDocumentExtractor;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.parser.pdf.PDFParserConfig;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.multipart.MultipartFile;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Common Document Parsing Service
 * Parsing multiple document formats with Apache Tika, extracting text content
 * For use in the knowledge base and curriculum vitae module
 */
@Slf4j
@Service
public class DocumentParseService {

    private static final int MAX_TEXT_LENGTH = 5 * 1024 * 1024; // 5MB

    private final TextCleaningService textCleaningService;
    private final ThreadPoolExecutor parseExecutor;
    private final DocumentParseProperties properties;

    public DocumentParseService(TextCleaningService textCleaningService) {
        this(textCleaningService, null, new DocumentParseProperties());
    }

    @Autowired
    public DocumentParseService(TextCleaningService textCleaningService,
                                @Qualifier("documentParseExecutor")
                                ThreadPoolExecutor parseExecutor,
                                DocumentParseProperties properties) {
        this.textCleaningService = textCleaningService;
        this.parseExecutor = parseExecutor;
        this.properties = properties;
    }

    /**
     * Parsing upload files, extracting text content
     *
     * @param file Uploaded files (support to PDF, DOCX, DOC, TXT, MD, etc.)
     * @return Text contents extracted
     */
    public String parseContent(MultipartFile file) {
        String fileName = file.getOriginalFilename();
        log.info("Start parsing file: {}", fileName);

        // Handle empty files
        if (file.isEmpty() || file.getSize() == 0) {
            log.warn("Can not open message: {}", fileName);
            return "";
        }

        try {
            String content = parseWithTimeout(file.getBytes());
            String cleanedContent = textCleaningService.cleanText(content);
            log.info("File parsing successful, text length extracted: {} Character", cleanedContent.length());
            return cleanedContent;
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            log.error("File reading failed: {}", ErrorLogSanitizer.summarize(e),
                ErrorLogSanitizer.forLogging(e));
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Could not read the file");
        }
    }

    /**
     * Resolve the contents of the file in the byte array
     *
     * @param fileBytes File Byte Array
     * @param fileName  Original filename (for log)
     * @return Text contents extracted
     */
    public String parseContent(byte[] fileBytes, String fileName) {
        log.info("Starts parsing files (bytes): {}", fileName);

        // Handle empty files
        if (fileBytes == null || fileBytes.length == 0) {
            log.warn("The byte array of the file is empty: {}", fileName);
            return "";
        }

        try {
            String content = parseWithTimeout(fileBytes);
            String cleanedContent = textCleaningService.cleanText(content);
            log.info("File parsing successful, text length extracted: {} Character", cleanedContent.length());
            return cleanedContent;
        } catch (BusinessException e) {
            throw e;
        }
    }

    /**
     * Core resolution: Resolution of documents by visible Parser + Context
     * <p>
     * Optimus point:
     * 1. Use BodyContentHandler to extract text only
     * 2. Disable EmbeddDocument Export, do not parsing embedded resources (photos, attachments)
     * 3. Configure PDFParserConfig, close the picture and comment extract
     * 4. Apparently assign Parser to Context, enhances robustness
     *
     * @param inputStream File Input Flow
     * @return Text contents extracted
     * @throws IOException     IO Unusual
     * @throws TikaException   Tika Parsing Anomalous
     * @throws SAXException    SAX Parsing anomaly
     */
    private String parseContent(InputStream inputStream) throws IOException, TikaException, SAXException {
        // 1. Create AutoDetect Solver
        AutoDetectParser parser = new AutoDetectParser();

        // 2. Creates content processor, receives only text, limiting the maximum length to 5MB
        BodyContentHandler handler = new BodyContentHandler(MAX_TEXT_LENGTH);

        // 3. Create metadata objects
        Metadata metadata = new Metadata();

        // 4. Create a parsing context
        ParseContext context = new ParseContext();

        // 5. Shows Parser to Context (enhanced robustness)
        context.set(Parser.class, parser);

        // 6. Disable embedded document resolution (key: avoid drawing photo references and temporary file paths)
        context.set(EmbeddedDocumentExtractor.class, new NoOpEmbeddedDocumentExtractor());

        // 7. PDF special configuration: close photo extraction, sort text by location
        PDFParserConfig pdfConfig = new PDFParserConfig();
        pdfConfig.setExtractInlineImages(false);
        pdfConfig.setSortByPosition(true); // Sort text by x/y coordinates, improve multi-column layout resolution order
        // Note: SetExtExactAnotations in Tika 2.9.2 may not exist, closing photo extraction is sufficient
        context.set(PDFParserConfig.class, pdfConfig);

        // 8. Execute Resolution
        parser.parse(inputStream, handler, metadata, context);

        // 9. Returns extracted text content
        return handler.toString();
    }

    private String parseWithTimeout(byte[] fileBytes) {
        if (parseExecutor == null) {
            return parseDirect(fileBytes);
        }
        var future = parseExecutor.submit(() -> {
            try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
                return parseContent(inputStream);
            }
        });
        try {
            return future.get(properties.getTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            log.error("File Parsing Timeout: timeoutMs={}", properties.getTimeout().toMillis(),
                ErrorLogSanitizer.forLogging(e));
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "File parsing timed out, please check the contents");
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "File parsing interrupted");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            log.error("File parsing failed: {}", ErrorLogSanitizer.summarize(cause),
                ErrorLogSanitizer.forLogging(cause));
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "File Parsing Failed");
        }
    }

    private String parseDirect(byte[] fileBytes) {
        try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
            return parseContent(inputStream);
        } catch (IOException | TikaException | SAXException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "File Parsing Failed");
        }
    }

    /**
     * Download files from storage and parse content
     *
     * @param storageService   Document storage services
     * @param storageKey       Storage Keys
     * @param originalFilename Original filename
     * @return Text contents extracted
     */
    public String downloadAndParseContent(FileStorageService storageService, String storageKey, String originalFilename) {
        try {
            byte[] fileBytes = storageService.downloadFile(storageKey);
            if (fileBytes == null || fileBytes.length == 0) {
                throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to download file");
            }
            return parseContent(fileBytes, originalFilename);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to download or parse the file: screenKey={}, error={}", storageKey,
                ErrorLogSanitizer.summarize(e), ErrorLogSanitizer.forLogging(e));
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to download or parse the file");
        }
    }
}
