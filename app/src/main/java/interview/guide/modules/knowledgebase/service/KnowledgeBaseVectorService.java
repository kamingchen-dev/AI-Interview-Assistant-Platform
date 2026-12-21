package interview.guide.modules.knowledgebase.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.log.ErrorLogSanitizer;
import interview.guide.common.transaction.TransactionalExecutor;
import jakarta.annotation.PostConstruct;
import interview.guide.modules.knowledgebase.repository.VectorRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Knowledge bank vector storage services
 * Responsible for document blocking, quantification and retrieval
 */
@Slf4j
@Service
public class KnowledgeBaseVectorService {

    /**
     * DashScope Embedding API Bulk Size Limit
     */
    private static final int MAX_BATCH_SIZE = 10;
    private static final String TEMP_KB_ID_PREFIX = "pending:";
    private static final String METADATA_KB_ID = "kb_id";
    private static final String METADATA_TARGET_KB_ID = "kb_target_id";
    private static final String METADATA_VECTOR_JOB_ID = "kb_vector_job_id";
    private static final String METADATA_CHUNK_STRATEGY = "chunk_strategy";
    private final VectorStore vectorStore;
    private final TextSplitter textSplitter;
    private final VectorRepository vectorRepository;
    private final TransactionalExecutor transactionalExecutor;
    private final KnowledgeBaseVectorProperties vectorProperties;
    private final KnowledgeBasePersistenceService persistenceService;

    @Autowired
    public KnowledgeBaseVectorService(
        VectorStore vectorStore,
        VectorRepository vectorRepository,
        TransactionalExecutor transactionalExecutor,
        KnowledgeBaseVectorProperties vectorProperties,
        KnowledgeBasePersistenceService persistenceService
    ) {
        this.vectorStore = vectorStore;
        this.vectorRepository = vectorRepository;
        this.transactionalExecutor = transactionalExecutor;
        this.vectorProperties = vectorProperties;
        this.persistenceService = persistenceService;
        // Chunk policy is driven by app.ai.rag. configuration (Sprint AI original parameters only, no overlap)
        this.textSplitter = vectorProperties.createTextSplitter();
    }

    KnowledgeBaseVectorService(VectorStore vectorStore, VectorRepository vectorRepository) {
        this(vectorStore, vectorRepository, null, new KnowledgeBaseVectorProperties(), null);
    }

    /**
     * Quantified and stored the contents of the knowledge base
     * @param knowledgeBaseId Knowledge base ID
     * @param content Knowledge base text content
     */
    public void vectorizeAndStore(Long knowledgeBaseId, String content) {
        vectorizeAndStore(knowledgeBaseId, content, () -> { });
    }

    /**
     * Quantified: The split is completed with each Embedding batch and then returned (the caller determines the stream).
     */
    public void vectorizeAndStore(Long knowledgeBaseId, String content, Runnable progressHeartbeat) {
        vectorizeAndStore(knowledgeBaseId, content, null, progressHeartbeat);
    }

    /**
     * Quantifies the performance step. The temporary vector is only increased when the current intergenerational is confirmed in the database lock.
     */
    public void vectorizeAndStore(Long knowledgeBaseId, String content, String attemptId,
                                  Runnable progressHeartbeat) {
        vectorizeAndStore(knowledgeBaseId, content, attemptId, progressHeartbeat,
            new SourceInfo("", "", null));
    }

    /** The document is used only for repossibility markings and not for forensics; the source information is provided by the operational entity that has been loaded. */
    public record SourceInfo(String name, String filename, String fileHash) {}

    public void vectorizeAndStore(Long knowledgeBaseId, String content, String attemptId,
                                  Runnable progressHeartbeat, SourceInfo source) {
        String jobId = null;
        try {
            if (knowledgeBaseId == null) {
                throw new IllegalArgumentException("You know, I can't just be empty.");
            }
            jobId = UUID.randomUUID().toString();
            log.info("Starts to quantify knowledge base: kbID={}, jobId={}, contentLength={}",
                knowledgeBaseId, jobId, content.length());

            // 1. Split Text
            String configJson = vectorConfigJson();
            String fileHash = source.fileHash() == null || source.fileHash().isBlank()
                ? DigestUtils.md5DigestAsHex(content.getBytes(StandardCharsets.UTF_8)) : source.fileHash();
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("source_kb_id", knowledgeBaseId.toString());
            metadata.put("source_name", source.name() == null ? "" : source.name());
            metadata.put("source_filename", source.filename() == null ? "" : source.filename());
            metadata.put("chunk_strategy", vectorProperties.getStrategyVersion());
            List<Document> chunks = textSplitter.apply(List.of(new Document(content, metadata)));
            for (int i = 0; i < chunks.size(); i++) {
                Document chunk = chunks.get(i);
                chunk.getMetadata().put("chunk_index", i);
                chunk.getMetadata().put("total_chunks", chunks.size());
                // Only metadata is stable; random document ID is kept, avoiding sending update to cover old official vectors.
                chunk.getMetadata().put("source_id", DigestUtils.md5DigestAsHex(
                    (fileHash + "\n" + configJson + "\n" + i).getBytes(StandardCharsets.UTF_8)));
            }

            log.info("Split document into {} chunks", chunks.size());

            // 2. Adds temporary medadata for each chuunk, which is then upgraded to full kb_id.
            applyPendingMetadata(chunks, knowledgeBaseId, jobId);

            // Break up the heart.
            progressHeartbeat.run();

            // 3. Quantified and stored in batch (DashScope API limit catch size < = 10)
            int totalChunks = chunks.size();
            int batchCount = (totalChunks + MAX_BATCH_SIZE - 1) / MAX_BATCH_SIZE; // Up
            log.info("Indexing {} chunks in {} batches, maximum per batch {} One.",
                    totalChunks, batchCount, MAX_BATCH_SIZE);
            for (int i = 0; i < batchCount; i++) {
                int start = i * MAX_BATCH_SIZE;
                int end = Math.min(start + MAX_BATCH_SIZE, totalChunks);
                List<Document> batch = chunks.subList(start, end);
                log.debug("Deal with the {}/{} Batch: chunks {}-{}", i + 1, batchCount, start + 1, end);
                vectorStore.add(batch);
                // Ebedding Batch Heart beat (call party current)
                progressHeartbeat.run();
            }
            if (attemptId != null && persistenceService != null) {
                persistenceService.activateVectorJobAndUpdateSnapshot(
                    knowledgeBaseId, attemptId, jobId, totalChunks, configJson);
            } else {
                activateVectorJob(knowledgeBaseId, jobId);
                // Compatibility direct call: after lifting has been successful, write the snapshot with a short-off independent transaction
                updateVectorizationSnapshot(knowledgeBaseId, totalChunks, configJson);
            }
            log.info("Knowledge base quantified: kbID={}, jobId={}, chunks={}, batches={}",
                    knowledgeBaseId, jobId, totalChunks, batchCount);
        } catch (Exception e) {
            cleanupPendingVectorJob(knowledgeBaseId, jobId);
            log.error("Could not index the knowledge base: kbID={}, jobId={}, error={}",
                knowledgeBaseId, jobId, ErrorLogSanitizer.summarize(e),
                ErrorLogSanitizer.forLogging(e));
            throw new BusinessException(ErrorCode.KNOWLEDGE_BASE_VECTORIZATION_FAILED,
                "Could not index the knowledge base");
        }
    }

    private void applyPendingMetadata(List<Document> chunks, Long knowledgeBaseId, String jobId) {
        String pendingKbId = TEMP_KB_ID_PREFIX + knowledgeBaseId + ":" + jobId;
        chunks.forEach(chunk -> {
            chunk.getMetadata().put(METADATA_KB_ID, pendingKbId);
            chunk.getMetadata().put(METADATA_TARGET_KB_ID, knowledgeBaseId.toString());
            chunk.getMetadata().put(METADATA_VECTOR_JOB_ID, jobId);
            // Write policy identifier before add: change only kb_id and not refill
            chunk.getMetadata().put(METADATA_CHUNK_STRATEGY, vectorProperties.getStrategyVersion());
        });
    }

    /**
     * Search for similarities based on multiple knowledge bases
     *
     * @param query Query Text
     * @param knowledgeBaseIds Knowledge bank ID list (search all if empty)
     * @param topK returns Top K result
     * @return List of relevant documents
     */
    public List<Document> similaritySearch(String query, List<Long> knowledgeBaseIds, int topK, double minScore) {
        // A cutover can occur between obtaining the query embedding and pgvector's SQL search.
        for (int attempt = 0; attempt < 2; attempt++) {
            long epoch = vectorRepository.activeEmbeddingEpoch();
            List<Document> hits = searchCurrentIndex(query, knowledgeBaseIds, topK, minScore);
            if (epoch == vectorRepository.activeEmbeddingEpoch()) return hits;
        }
        throw new BusinessException(ErrorCode.KNOWLEDGE_BASE_QUERY_FAILED, "Vector index is switching. Please try again.");
    }

    private List<Document> searchCurrentIndex(String query, List<Long> knowledgeBaseIds, int topK, double minScore) {
        log.info("Vector Similarity Search: queryLength={}, kbIds={}, topK={}, minScore={}",
            query.length(), knowledgeBaseIds, topK, minScore);

        try {
            SearchRequest.Builder builder = SearchRequest.builder()
                .query(query)
                .topK(Math.max(topK, 1));

            if (minScore > 0) {
                builder.similarityThreshold(minScore);
            }

            if (knowledgeBaseIds != null && !knowledgeBaseIds.isEmpty()) {
                builder.filterExpression(buildKbFilterExpression(knowledgeBaseIds));
            }

            List<Document> results = vectorStore.similaritySearch(builder.build());
            if (results == null) {
                return List.of();
            }

            // Apply topK limiting in case VectorStore returns more than requested
            List<Document> limitedResults = results.stream()
                .limit(topK)
                .collect(Collectors.toList());

            log.info("Search complete: found {} A related document", limitedResults.size());
            return limitedResults;

        } catch (Exception e) {
            log.warn("Failed to pre-screen vector search, back to local filter: {}",
                ErrorLogSanitizer.summarize(e), ErrorLogSanitizer.forLogging(e));
            return similaritySearchFallback(query, knowledgeBaseIds, topK, minScore);
        }
    }

    private List<Document> similaritySearchFallback(String query, List<Long> knowledgeBaseIds, int topK, double minScore) {
        try {
            // Refund search remains topK/minScore to avoid the bottom path introducing too many weak associated hits
            SearchRequest.Builder builder = SearchRequest.builder()
                .query(query)
                .topK(Math.max(topK * 3, topK));
            if (minScore > 0) {
                builder.similarityThreshold(minScore);
            }

            List<Document> allResults = vectorStore.similaritySearch(builder.build());
            if (allResults == null || allResults.isEmpty()) {
                return List.of();
            }

            if (knowledgeBaseIds != null && !knowledgeBaseIds.isEmpty()) {
                allResults = allResults.stream()
                    .filter(doc -> isDocInKnowledgeBases(doc, knowledgeBaseIds))
                    .collect(Collectors.toList());
            }

            List<Document> results = allResults.stream()
                .limit(topK)
                .collect(Collectors.toList());

            log.info("Refund search complete: found {} A related document", results.size());
            return results;
        } catch (Exception e) {
            log.error("Can not get folder: %s: %s: {}", ErrorLogSanitizer.summarize(e),
                ErrorLogSanitizer.forLogging(e));
            throw new BusinessException(ErrorCode.KNOWLEDGE_BASE_QUERY_FAILED,
                "Vector search failed");
        }
    }

    private boolean isDocInKnowledgeBases(Document doc, List<Long> knowledgeBaseIds) {
        Object kbId = doc.getMetadata().get("kb_id");
        if (kbId == null) {
            return false;
        }
        try {
            Long kbIdLong = kbId instanceof Long
                ? (Long) kbId
                : Long.parseLong(kbId.toString());
            return knowledgeBaseIds.contains(kbIdLong);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String buildKbFilterExpression(List<Long> knowledgeBaseIds) {
        String values = knowledgeBaseIds.stream()
            .filter(Objects::nonNull)
            .map(String::valueOf)
            .map(id -> "'" + id + "'")
            .collect(Collectors.joining(", "));
        return "kb_id in [" + values + "]";
    }

    /**
     * Remove all vector data from the specified knowledge base
     * Qualified to Victor Repository
     *
     * @param knowledgeBaseId Knowledge base ID
     */
    public void deleteByKnowledgeBaseId(Long knowledgeBaseId) {
        try {
            deleteByKnowledgeBaseIdStrict(knowledgeBaseId);
        } catch (Exception e) {
            log.error("Failed to delete vector data: kbID={}, error={}", knowledgeBaseId,
                ErrorLogSanitizer.summarize(e), ErrorLogSanitizer.forLogging(e));
            // Do not drop anomalies, allow continuation of other removal operations
            // If there is a need for strict assurances, the following comments can be deleted.
            // The throw new BusinessExption (ErrorCode.KNOWLEDGE_BASE_DELETE_FAILED), "Delete vector data failed");
        }
    }

    private void deleteByKnowledgeBaseIdStrict(Long knowledgeBaseId) {
        runVectorRepositoryMutation(() -> vectorRepository.deleteByKnowledgeBaseId(knowledgeBaseId));
    }

    private void activateVectorJob(Long knowledgeBaseId, String jobId) {
        runVectorRepositoryMutation(() -> {
            vectorRepository.deleteByKnowledgeBaseId(knowledgeBaseId);
            vectorRepository.promoteVectorJob(knowledgeBaseId, jobId);
        });
    }

    /**
     * A snapshot of the configuration that has been quantified successfully: ChuckCount, VectorConfig (without key JSON), vectorizedAt.
     * Failed (including cleanup) paths will not be called; they are not written in the same thing as Embeding.
     */
    private void updateVectorizationSnapshot(Long knowledgeBaseId, int chunkCount,
                                             String configJson) {
        if (persistenceService == null) {
            return;
        }
        Runnable update = () -> persistenceService.updateVectorizationSnapshot(
            knowledgeBaseId, chunkCount, configJson);
        if (transactionalExecutor == null) {
            update.run();
            return;
        }
        transactionalExecutor.run(update);
    }

    private String vectorConfigJson() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("splitter", vectorProperties.getSplitter());
        config.put("chunkSize", vectorProperties.getChunkSize());
        config.put("minChunkSizeChars", vectorProperties.getMinChunkSizeChars());
        config.put("minChunkLengthToEmbed", vectorProperties.getMinChunkLengthToEmbed());
        config.put("maxNumChunks", vectorProperties.getMaxNumChunks());
        config.put("keepSeparator", vectorProperties.isKeepSeparator());
        config.put("punctuationMarks", vectorProperties.getPunctuationMarks());
        config.put("effectivePunctuationMarks", vectorProperties.getEffectivePunctuationMarks());
        config.put("strategyVersion", vectorProperties.getStrategyVersion());
        try {
            return new tools.jackson.databind.ObjectMapper().writeValueAsString(config);
        } catch (tools.jackson.core.JacksonException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to sequence snapshot to quantify");
        }
    }

    private void cleanupPendingVectorJob(Long knowledgeBaseId, String jobId) {
        if (jobId == null) {
            return;
        }
        try {
            runVectorRepositoryMutation(() -> vectorRepository.deleteByVectorJobId(jobId));
        } catch (Exception cleanupError) {
            log.warn("Failed to clean provisional vector data, follow up with jobId: kbId={}, jobId={}, error={}",
                knowledgeBaseId, jobId, ErrorLogSanitizer.summarize(cleanupError),
                ErrorLogSanitizer.forLogging(cleanupError));
        }
    }

    private void runVectorRepositoryMutation(Runnable action) {
        if (transactionalExecutor == null) {
            action.run();
            return;
        }
        transactionalExecutor.run(action);
    }
}
