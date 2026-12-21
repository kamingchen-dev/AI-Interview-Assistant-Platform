package interview.guide.infrastructure.file;

import lombok.extern.slf4j.Slf4j;
import org.apache.tika.extractor.EmbeddedDocumentExtractor;
import org.apache.tika.metadata.Metadata;
import org.xml.sax.ContentHandler;

import java.io.InputStream;

/**
 * An empty-operated embedded document extractor
 * Use to disable Tika's resolution of embedded resources (photos, accessories, etc.)
 *
 */
@Slf4j
public class NoOpEmbeddedDocumentExtractor implements EmbeddedDocumentExtractor {

    /**
     * Should the embedded document be parsed
     *
     * @param metadata Document metadata
     * @return always returns false, disables the embedded document parsing
     */
    @Override
    public boolean shouldParseEmbedded(Metadata metadata) {
        // Recorded skipped embedded documents (using string constants, compatible with different Tika versions)
        String resourceName = metadata.get("resourceName");
        if (resourceName != null) {
            log.debug("Skip embedded document: {}", resourceName);
        }
        return false;
    }

    /**
     * Parsing embedded documents (empty implementation)
     *
     * @param stream   Input Flow
     * @param handler  Content Processor
     * @param metadata Metadata
     * @param outputHtml Whether HTML should be exported
     */
    @Override
    public void parseEmbedded(
            InputStream stream,
            ContentHandler handler,
            Metadata metadata,
            boolean outputHtml) {
        // Emptyly achieved, no operation performed
        // This method will not be called because of the should ParseEmbeded return false
    }
}
