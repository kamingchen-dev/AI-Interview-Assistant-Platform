# Backend architecture

The platform is a Spring Boot monolith organized by domain. Controllers validate input and delegate, services coordinate workflows, and repositories persist state with Spring Data JPA or SQL. Nginx serves the React interface and proxies the API, SSE streams, and voice WebSockets.

The `resume` module owns uploaded resumes and their analysis history. The `knowledgebase` module owns document indexing, RAG chat, and document-based questions. The `interview`, `voiceinterview`, and `interviewschedule` modules own their sessions or appointments. The shared `common` and `infrastructure` packages provide AI clients, Redis Streams, S3, Tika, and PDF export.

## Resume processing

1. [ResumeController](app/src/main/java/interview/guide/modules/resume/ResumeController.java) accepts a multipart upload and applies per-IP and global rate limits. [ResumeUploadService](app/src/main/java/interview/guide/modules/resume/service/ResumeUploadService.java) enforces the 10 MiB application limit and checks the MIME type detected by Tika.
2. The upload service hashes the bytes with SHA-256 and checks for an existing record. [ResumePersistenceService](app/src/main/java/interview/guide/modules/resume/service/ResumePersistenceService.java) uses a short transaction and a row lock when a matching record exists. If no record exists, concurrent requests can all proceed to storage. PostgreSQL's unique constraint on the file hash settles the later insert race.
3. For a new file, [ResumeParseService](app/src/main/java/interview/guide/modules/resume/service/ResumeParseService.java) delegates to [DocumentParseService](app/src/main/java/interview/guide/infrastructure/file/DocumentParseService.java) and [TextCleaningService](app/src/main/java/interview/guide/infrastructure/file/TextCleaningService.java). [FileStorageService](app/src/main/java/interview/guide/infrastructure/file/FileStorageService.java) stores the original under a unique S3 key and closes the upload stream. A separate insert transaction saves the cleaned text and pending analysis state. After a rejected insert, the upload service attempts an idempotent deletion of that request's key. On a concurrent hash conflict, it then locks the winning row and increments the access count. If the database commit outcome is uncertain, it retains the object to protect a possible committed reference.
4. After the insert transaction commits, the winning upload sends the resume ID to Redis. [AnalyzeStreamConsumer](app/src/main/java/interview/guide/modules/resume/listener/AnalyzeStreamConsumer.java) uses the database text and can recover missing text from the stored file. The fallback update checks for processing state and the active attempt ID. Manual reanalysis resets analysis state and the recovery budget before submitting a new job. The worker locks the resume row and checks ownership before committing the report and completed status together.
5. [ResumeDeleteService](app/src/main/java/interview/guide/modules/resume/service/ResumeDeleteService.java) removes the original object only after the database transaction deletes the resume, reports, and associated mock interview records. A failed database transaction leaves the original available.

Validation, deduplication, extraction, storage, the database insert, and enqueueing are on the upload request path. AI grading runs afterward. Upload latency depends on the file and infrastructure.

The [upload unit tests](app/src/test/java/interview/guide/modules/resume/service/ResumeUploadServiceTest.java) isolate the service's error handling and call order. The [Docker integration tests](app/src/test/java/interview/guide/modules/resume/service/ResumeUploadServiceIntegrationTest.java) run real HTTP requests, database transactions, Redis deliveries, and S3 calls. A test-only barrier holds all four requests after storage and before insertion. The test checks the database row, analysis history, access count, stream message count, and final S3 content.

## Document indexing and retrieval

[KnowledgeBaseUploadService](app/src/main/java/interview/guide/modules/knowledgebase/service/KnowledgeBaseUploadService.java) validates a file up to 50 MiB, stores the original, persists metadata, and publishes a job. The worker downloads and parses the document after the upload request returns. [VectorizeStreamConsumer](app/src/main/java/interview/guide/modules/knowledgebase/listener/VectorizeStreamConsumer.java) and [KnowledgeBaseVectorService](app/src/main/java/interview/guide/modules/knowledgebase/service/KnowledgeBaseVectorService.java) use a Spring AI text splitter and batch embeddings. Chunks carry source names, filenames, and sequence numbers. A short transaction publishes a completed vectorization job by replacing the previous visible chunks with staged rows.

[Flyway](app/src/main/resources/db/migration/V20260723__ensure_pgvector_store.sql) creates the 1,024-dimensional vector column and a cosine HNSW index. An embedding configuration change requires compatible re-embedding. [EmbeddingIndexRebuildService](app/src/main/java/interview/guide/modules/knowledgebase/service/EmbeddingIndexRebuildService.java) stages copies and switches the active embedding generation after validation.

[KnowledgeBaseQueryService](app/src/main/java/interview/guide/modules/knowledgebase/service/KnowledgeBaseQueryService.java) can use conversation history to rewrite a question. It tries the rewritten query first and can fall back to the original. An optional configuration searches both variants and merges the results. [RetrievalPolicy](app/src/main/java/interview/guide/modules/knowledgebase/service/RetrievalPolicy.java) measures the original trimmed query without whitespace.

| Default query length | Top K | Minimum similarity |
| --- | ---: | ---: |
| Up to 4 characters | 20 | 0.18 |
| 5–12 characters | 12 | 0.28 |
| Over 12 characters | 8 | 0.28 |

Retrieval is scoped to the selected knowledge bases. When no passages match, the service returns a fixed insufficient-evidence response. With matches, it gives labeled passages to the chat model and adds a source list to a substantive answer. The labels identify retrieved excerpts. The generated answer can still contain unsupported statements. [RagSources](app/src/main/java/interview/guide/modules/knowledgebase/service/RagSources.java) · [RagChatController](app/src/main/java/interview/guide/modules/knowledgebase/RagChatController.java)

## AI providers and validation

[LlmProviderRegistry](app/src/main/java/interview/guide/common/ai/LlmProviderRegistry.java) builds Spring AI chat clients and embedding models. Tool-capable interview clients can load curated skill material through SkillsTool. The job-description parser uses a plain client for providers that require structured output calls without tools. [InterviewSkillService](app/src/main/java/interview/guide/modules/interview/skill/InterviewSkillService.java)

[StructuredOutputInvoker](app/src/main/java/interview/guide/common/ai/StructuredOutputInvoker.java) uses Spring AI schema validation by default and retries conversion or validation failures. [ResumeGradingService](app/src/main/java/interview/guide/modules/resume/service/ResumeGradingService.java) rejects duplicate JSON keys, trailing values, missing or null score fields, numbers represented as strings or fractions, and scores outside the rubric. The limits are 40 for project experience, 20 for skill match, 15 each for content and structure, and 10 for expression. The overall score must equal the sum. A rejected report follows the bounded retry path before the stream worker can mark the task failed. The resume detail page shows a prior saved report alongside the latest attempt status.

## Delivery, transactions, and recovery

- The [producer](app/src/main/java/interview/guide/common/async/AbstractStreamProducer.java) publishes an ID and retry count after the database write. PostgreSQL records the task state independently of the Redis message. A producer that detects enqueue failure can mark the pending job failed, and a user can retry it.
- The [consumer](app/src/main/java/interview/guide/common/async/AbstractStreamConsumer.java) uses consumer groups and acknowledges successful, invalid, or obsolete deliveries. [RedisService](app/src/main/java/interview/guide/infrastructure/redis/RedisService.java) scans pending entries with auto-claim before reading new messages. The default pending idle threshold is five minutes. The base consumer allows up to three retry deliveries for a failed attempt.
- Resume and indexing jobs claim a pending row with a conditional update and write an attempt ID. Heartbeats and terminal updates check that ID. Pending or processing records can be recovered by database schedulers after configured thresholds. Question generation has its own task state and recovery policy. [Resume recovery](app/src/main/java/interview/guide/modules/resume/listener/ResumeAnalysisRecoveryScheduler.java) · [Indexing recovery](app/src/main/java/interview/guide/modules/knowledgebase/listener/VectorizeRecoveryScheduler.java) · [Question generation recovery](app/src/main/java/interview/guide/modules/knowledgebase/listener/QuestionGenerationRecoveryScheduler.java)
- The database, S3, and Redis have separate commit boundaries. An uncertain database commit, failed S3 cleanup, or process interruption after upload can leave an object for manual reconciliation.
- The resume report and terminal status share a PostgreSQL transaction. Redis delivery and model calls can repeat after interruptions. Attempt ownership prevents obsolete workers from writing a report.

## Data and operational boundaries

Flyway manages the PostgreSQL schema and Hibernate validates it at startup. Foreign keys link resume reports and interview sessions to resumes. Business responses ordinarily use `Result<T>`, with application error codes in the response body. File downloads and SSE use their own HTTP response types. Selected endpoints use Redis-backed sliding-window rate limits. [Schema](app/src/main/resources/db/migration/V1__init_schema.sql) · [Exception handler](app/src/main/java/interview/guide/common/exception/GlobalExceptionHandler.java) · [Rate limiting](app/src/main/java/interview/guide/common/aspect/RateLimitAspect.java)

The Compose setup targets a trusted local user. The main stack publishes only the web and API ports on loopback. Development infrastructure also publishes ports on loopback for host development.

Uploads pass through size and MIME checks. Tika skips embedded resources and inline PDF images, and the parser enforces a 5 Mi-character extracted text limit. The default executor has two workers and a 20-job queue, and calls wait up to two minutes. Timeout cancellation is best effort and parsing runs in the application process. External model providers receive the text needed for analysis or retrieval.
