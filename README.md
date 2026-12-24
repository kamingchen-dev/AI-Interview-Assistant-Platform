# AI Interview Assistant Platform

A local interview practice workspace for reviewing resumes, running mock interviews, and asking questions about uploaded study materials. Spring Boot handles document processing and interview state, Redis Streams runs background jobs, and PostgreSQL with pgvector powers retrieval-augmented generation (RAG).

This English-language portfolio edition adapts [Snailclimb/interview-guide](https://github.com/Snailclimb/interview-guide/tree/cda5af3bb18f65d1fe7e694f1fcad89eac80ce73). See [Engineering Improvements in This Portfolio Version](#engineering-improvements-in-this-portfolio-version) for the verified changes.

- **Resume review** — Upload PDF, DOCX, DOC, or TXT files, follow analysis progress, and export feedback as a PDF.
- **Text mock interviews** — Practise by technical track or job description and review the resulting feedback.
- **Voice mock interviews** — Practise with a microphone, live transcription, and spoken replies through a configured speech provider.
- **Knowledge base** — Index study documents, ask questions with streamed answers and source references, and generate questions for document-based mock interviews.
- **Interview calendar** — Create and update appointments and track their status.
- **AI provider settings** — Configure chat and embedding providers for the local application.

![The running English mock interview screen with the Java Backend track selected](demo/mock-interview.jpg)

## Backend architecture

```mermaid
flowchart LR
    UI["React UI via Nginx"] <-->|"REST, SSE, WebSocket"| API["Spring Boot API"]
    API -->|"detect and parse resumes"| Tika["Apache Tika"]
    API -->|"store uploads"| Storage["RustFS / S3"]
    API -->|"persist records"| DB["PostgreSQL / pgvector"]
    API -->|"enqueue work"| Redis["Redis Streams"]
    Redis -->|"consumer groups"| Worker["Background workers"]
    Worker -->|"read original files"| Storage
    Worker -->|"parse knowledge documents"| Tika
    Worker -->|"analysis and embeddings"| Models["Spring AI / model providers"]
    Worker -->|"write results and vectors"| DB
    API -->|"retrieve chunks"| DB
    API -->|"rewrite questions and generate answers"| Models
```

| Layer | Stack |
| --- | --- |
| API and AI | Java 21, Spring Boot 4.1.0, Spring AI 2.0.0, Gradle 9.6.1 |
| Data and jobs | PostgreSQL 16 with pgvector, Flyway, Redis 7, Redisson 4.0.0 |
| Documents | RustFS 1.1.0, Apache Tika 3.4.0, iText 8.0.5 |
| Browser | React 18.3, TypeScript 5.6, Vite 5.4, Tailwind CSS 4.1, Nginx |

### Core workflows

1. **Resume upload and deduplication.** After checking size and MIME type, the upload service looks up a SHA-256 hash. The existing PostgreSQL unique constraint decides concurrent inserts. After a rejected insert, a losing request attempts to delete its own S3 object, then locks and updates the existing row in a separate transaction.
2. **Asynchronous resume analysis.** The committed resume ID goes to Redis Streams. The consumer claims an attempt in PostgreSQL and commits its report with the completed status in one transaction. Redis can reclaim idle deliveries, and scheduled jobs recover stalled records.
3. **Document ingestion.** A background worker downloads the original from RustFS, parses it with Tika, splits the text, and embeds the chunks. An atomic database write publishes the completed vector index for the document.
4. **RAG retrieval.** The query service can rewrite a follow-up using chat history. It uses the original question's length to select a retrieval limit and similarity threshold, searches within the selected documents, and streams an answer with matching source labels.
5. **AI grading validation.** A typed response checks integer scores, five dimension limits, and the total before a report can be stored. Invalid output follows the bounded structured-response retry path.

See [Backend architecture and trade-offs](ARCHITECTURE.md) for source links, transaction boundaries, and recovery details.

## Run locally

Use a current Docker Desktop or Docker Engine 28 or newer with Docker Compose v2. The images include Java and Node.js. For host builds and tests, install **JDK 21**, **Node.js 24**, and **pnpm 11.25.0**.

1. Clone the repository and create the local environment file.

   ```sh
   git clone https://github.com/kamingchen-dev/AI-Interview-Assistant-Platform.git
   cd AI-Interview-Assistant-Platform
   test -e .env || cp .env.example .env
   ```

2. Set `AI_BAILIAN_API_KEY`, `AI_BAILIAN_BASE_URL`, `AI_MODEL`, and `AI_EMBEDDING_MODEL` for your provider. Use a 1,024-dimensional embedding model. Set a database password and RustFS credentials, then run `openssl rand -hex 32` twice to generate separate values for `APP_AI_CONFIG_ENCRYPTION_KEY` and `RUSTFS_RPC_SECRET`. Keep these values in your local `.env`.
3. Build and start the stack, then open [http://localhost:8088](http://localhost:8088). Adjust the commands if you change `WEB_PORT` or `API_PORT`.

   ```sh
   docker compose config --quiet
   docker compose up -d --build --wait
   docker compose ps
   curl --fail --retry 8 --retry-all-errors http://127.0.0.1:8080/actuator/health
   ```

The app is designed for a trusted local user. The provided stack publishes the web and API ports on loopback and keeps PostgreSQL, Redis, and RustFS inside the Compose network. The application has no account or ownership layer. Run `docker compose stop` to stop the services and keep the local data.

A local OpenAI-compatible server can supply chat, streaming, JSON responses, and embeddings. Use its `/v1` base URL and model IDs in `.env`. Docker Desktop can reach a host model server at `host.docker.internal`. Voice interviews also need microphone permission and working speech recognition and synthesis credentials. Configure `APP_VOICE_ASR_API_KEY`, `APP_VOICE_TTS_API_KEY`, and the corresponding regional URLs if needed.

| Configuration | Environment variables |
| --- | --- |
| Chat and 1,024-dimensional embeddings | `AI_BAILIAN_BASE_URL`, `AI_BAILIAN_API_KEY`, `AI_MODEL`, `AI_EMBEDDING_MODEL` |
| Local credentials | `POSTGRES_PASSWORD`, `RUSTFS_ACCESS_KEY`, `RUSTFS_SECRET_KEY` |
| Required installation secrets | `APP_AI_CONFIG_ENCRYPTION_KEY`, `RUSTFS_RPC_SECRET` |
| Loopback ports | `WEB_PORT` (8088), `API_PORT` (8080) |

The [environment template](.env.example) lists the local and development defaults.

## Demo with fictional data

1. In **Resume Review**, upload [alex-morgan-resume.txt](demo/alex-morgan-resume.txt). Open the completed report and export it as PDF.
2. In **Knowledge Base**, upload [redis-streams.md](demo/redis-streams.md). Once indexing finishes, select it in **Knowledge Chat** and ask “When can a worker reclaim an abandoned message?” The example document specifies **45 seconds**.
3. In **Mock Interview**, choose **Java Backend**. Complete a text interview and open its report from **Interview History**.
4. In **Interview Schedule**, add an appointment and reopen it from the calendar.

![Knowledge Chat at 630 pixels, showing an answer, its source, and the question field](demo/knowledge-chat-mobile.jpg)

The chat screenshot was captured from the running Compose app with the fictional study document and a local model fixture.

## Build and test

```sh
./gradlew :app:test --rerun-tasks --no-daemon
./gradlew build --no-daemon
pnpm --dir frontend install --frozen-lockfile
pnpm --dir frontend exec tsc --noEmit
pnpm --dir frontend run build
find frontend/src -name '*.test.ts' -print0 | xargs -0 node --test
pnpm --dir frontend exec playwright install chromium
VITE_API_BASE_URL='' pnpm --dir frontend run test:e2e
```

The Java 21 backend check passed 995 tests and skipped 35 disabled cases. The suite includes Docker-backed Redis, PostgreSQL, and RustFS tests and Tika integration tests. The frontend passed TypeScript, the Vite production build, 34 Node unit tests, and 35 Chromium Playwright tests. The browser regressions cover Knowledge Chat at 390, 630, 768, 1024, and 1440 CSS pixels, including switching conversations during a request. They also check that the schedule controls fit and late appointments appear at 390 and 1024 CSS pixels. The default suites use test doubles for model calls. Live AI evaluation is opt-in.

A focused resume regression starts PostgreSQL, Redis, and RustFS 1.1.0 with Testcontainers. It uses temporary storage, dynamically assigned ports, and a local Spring AI model stub. Start Docker and run from the repository root.

```sh
./gradlew :app:test --tests '*ResumeUploadServiceIntegrationTest' --rerun-tasks --no-daemon
```

The test sends four simultaneous HTTP uploads and waits until all four objects have been written before allowing the competing inserts. It checks the shared resume ID, database and Redis counts, access counter, and the remaining object's SHA-256. Other cases verify that failed reanalysis preserves history, that reporting and completion roll back together, and that S3 deletion follows database commit. Docker-dependent cases are reported as skipped when Docker is unavailable. [Integration regression](app/src/test/java/interview/guide/modules/resume/service/ResumeUploadServiceIntegrationTest.java)

A separate clean Docker run exercised real PostgreSQL, Redis, RustFS, and the built web and API images. With an OpenAI-compatible local test fixture it verified PDF, DOCX, DOC, and TXT resume uploads, concurrent deduplication, report export and rejection of invalid scores. It also covered pgvector indexing and source references over SSE, text interview evaluation, and scheduling.

To validate both Compose templates with disposable values, run these commands from the repository root.

```sh
APP_AI_CONFIG_ENCRYPTION_KEY=compose-validation-placeholder \
RUSTFS_RPC_SECRET=compose-validation-placeholder \
  docker compose --env-file .env.example config --quiet

APP_AI_CONFIG_ENCRYPTION_KEY=compose-validation-placeholder \
RUSTFS_RPC_SECRET=compose-validation-placeholder \
  docker compose --env-file .env.example -f docker-compose.dev.yml config --quiet
```

## Known limitations

- This is a single-user local demo. Upload trusted sample files because Tika runs in the application process. A configured external model provider receives the text required by each AI operation.
- The release checks use scripted model responses. Model answer quality, live speech recognition, and live speech synthesis remain outside that verification.
- PostgreSQL, Redis, and S3 commit independently. Redis deliveries or model calls can repeat after interruptions. An uncertain commit or failed S3 cleanup can leave an object for manual reconciliation.
- The full ESLint scan still reports legacy issues outside the edited frontend files. Vite reports a size advisory for the syntax-highlighting bundle, which loads when a reply displays a code block.

## Engineering Improvements in This Portfolio Version

| Change | Implementation and verification |
| --- | --- |
| Concurrent resume uploads | Used the existing hash uniqueness constraint with a row-locked duplicate lookup and recovery after an insert conflict. The losing request cleans up its own S3 object and returns the committed resume ID. [Upload service](app/src/main/java/interview/guide/modules/resume/service/ResumeUploadService.java) · [Docker integration tests](app/src/test/java/interview/guide/modules/resume/service/ResumeUploadServiceIntegrationTest.java) |
| Analysis history and deletion | Committed a report and its completed status under the attempt lock. Protected prior reports and access counts on retry, kept saved reports available in the UI, and moved original-file deletion after relational commit. [Persistence service](app/src/main/java/interview/guide/modules/resume/service/ResumePersistenceService.java) · [Resume browser tests](frontend/e2e/resume-review.spec.ts) |
| Resume grading validation | Enforced the existing five-part rubric and strict JSON types before persistence. Regression tests exercise score bounds, totals, malformed fields, and retries through Spring AI. [Grading service](app/src/main/java/interview/guide/modules/resume/service/ResumeGradingService.java) · [Grading tests](app/src/test/java/interview/guide/modules/resume/service/ResumeGradingServiceTest.java) |
| Document parsing compatibility | Upgraded Apache Tika from 2.9.2 to 3.4.0. Added automated PDF and DOCX parsing and MIME checks, plus character-budget and timeout regressions. The suite also exercises TXT, and a separate Docker smoke test verified legacy DOC. [Parser](app/src/main/java/interview/guide/infrastructure/file/DocumentParseService.java) · [Parsing tests](app/src/test/java/interview/guide/infrastructure/file/DocumentParseIntegrationTest.java) |
| Local infrastructure | Restricted published ports to loopback and replaced the RustFS release candidate with stable 1.1.0. Verified S3 operations on a fresh volume and read the fixtures from a copy of a release-candidate volume. [Main Compose](docker-compose.yml) · [Development Compose](docker-compose.dev.yml) · [Storage tests](app/src/test/java/interview/guide/infrastructure/file/FileStorageServiceTest.java) |
| Responsive frontend | Kept chat, citations and the composer accessible across five viewport widths. The resume list now shows linked mock interview counts, and the calendar displays late appointments. [Knowledge Chat browser tests](frontend/e2e/knowledgebase-chat.spec.ts) · [Calendar browser test](frontend/e2e/interview-schedule.spec.ts) |
| Reproducible portfolio setup | Packaged the English frontend and backend for Docker, moved the build to Java 21, and added CI, fictional samples, and clean-clone verification. [GitHub Actions](.github/workflows/backend-ci.yml) · [Demo data](demo/) |

Codex assisted with implementation and verification.

## Upstream Project and Attribution

[Snailclimb/interview-guide](https://github.com/Snailclimb/interview-guide) is the original project. This version is a portfolio adaptation of upstream commit [`cda5af3bb18f65d1fe7e694f1fcad89eac80ce73`](https://github.com/Snailclimb/interview-guide/tree/cda5af3bb18f65d1fe7e694f1fcad89eac80ce73).

The upstream authors and contributors built the original React interface, text and voice interviews, interview scheduling, question generation, and provider settings. The inherited backend includes Apache Tika parsing, resume deduplication with SHA-256 and a PostgreSQL unique constraint, Redis Streams producers and consumers, pgvector indexing, query rewriting, and Top-K retrieval. Resume MIME checks, upload size limits, embedded resource exclusions, extracted-text limits, and parser timeouts are also inherited.

The repository retains the [AGPL-3.0 license](LICENSE), [source notices](NOTICE.md), and [individual font notices](app/src/main/resources/fonts/README.md).
