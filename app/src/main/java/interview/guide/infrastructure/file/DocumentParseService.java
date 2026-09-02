package interview.guide.infrastructure.file;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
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
import org.springframework.web.multipart.MultipartFile;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;


@Slf4j
@Service
public class DocumentParseService {
    private final TextCleaningService textCleaningService;
    private final DocumentParsingProperties parsingProperties;

    public DocumentParseService(
        TextCleaningService textCleaningService,
        DocumentParsingProperties parsingProperties
    ) {
        this.textCleaningService = textCleaningService;
        this.parsingProperties = parsingProperties;
    }


    public String parseContent(MultipartFile file) {
        String fileName = file.getOriginalFilename();
        log.info("Parsing document: {}", fileName);

        if (file.isEmpty() || file.getSize() == 0) {
            log.warn("Document is empty: {}", fileName);
            return "";
        }

        try (InputStream inputStream = file.getInputStream()) {
            return parseAndClean(inputStream, fileName);
        } catch (IOException | TikaException | SAXException e) {
            log.error("文件解析失败: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "文件解析失败: " + e.getMessage());
        }
    }


    public String parseContent(byte[] fileBytes, String fileName) {
        log.info("Parsing document from byte array: {}", fileName);

        if (fileBytes == null || fileBytes.length == 0) {
            log.warn("Document byte array is empty: {}", fileName);
            return "";
        }

        try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
            return parseAndClean(inputStream, fileName);
        } catch (IOException | TikaException | SAXException e) {
            log.error("文件解析失败: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "文件解析失败: " + e.getMessage());
        }
    }


    private String parseAndClean(InputStream inputStream, String fileName)
        throws IOException, TikaException, SAXException {
        AutoDetectParser parser = new AutoDetectParser();
        BodyContentHandler handler = new BodyContentHandler(parsingProperties.getMaxExtractedCharacters());
        Metadata metadata = new Metadata();
        ParseContext context = new ParseContext();
        context.set(Parser.class, parser);
        context.set(EmbeddedDocumentExtractor.class, new NoOpEmbeddedDocumentExtractor());

        PDFParserConfig pdfConfig = new PDFParserConfig();
        pdfConfig.setExtractInlineImages(false);
        pdfConfig.setSortByPosition(parsingProperties.isSortPdfTextByPosition());
        context.set(PDFParserConfig.class, pdfConfig);

        parser.parse(inputStream, handler, metadata, context);
        String cleanedText = textCleaningService.cleanText(handler.toString());
        log.info("Document parsed: fileName={}, extractedCharacters={}", fileName, cleanedText.length());
        return cleanedText;
    }

}
