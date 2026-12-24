# AI Interview Assistant Platform

A local workspace for reviewing resumes, practising interviews, and asking questions about uploaded study documents. This portfolio adaptation of [Snailclimb/interview-guide](https://github.com/Snailclimb/interview-guide) focuses on reliable resume processing across PostgreSQL, Redis Streams, and S3, with integration tests that exercise all three.

[![Java 21](https://img.shields.io/badge/Java-21-4c51bf?logo=openjdk&logoColor=white)](#technology-stack)
[![Spring Boot 4.1.0](https://img.shields.io/badge/Spring%20Boot-4.1.0-6DB33F?logo=springboot&logoColor=white)](#technology-stack)
[![Build and test on main](https://github.com/kamingchen-dev/AI-Interview-Assistant-Platform/actions/workflows/backend-ci.yml/badge.svg?branch=main&event=push)](https://github.com/kamingchen-dev/AI-Interview-Assistant-Platform/actions/workflows/backend-ci.yml)
[![AGPL-3.0 license](https://img.shields.io/badge/License-AGPL--3.0-64748b)](LICENSE)

[Engineering improvements](#engineering-improvements-in-this-portfolio-version) · [Quick Start](#quick-start) · [Demo walkthrough](#demo-walkthrough)

## Screenshots

![Desktop resume analysis for fictional candidate Alex Morgan, showing the score breakdown, feedback, and PDF export](demo/resume-analysis-report.jpg)

<details>
<summary>Knowledge Chat, mock interviews, and interview scheduling</summary>

**Knowledge Chat on a compact screen**

![Knowledge Chat at 630 pixels with a Redis Streams answer, its source reference, and the question field](demo/knowledge-chat-mobile.jpg)

**Mock interview setup**

![Desktop mock interview setup with the Java Backend track selected](demo/mock-interview.jpg)

**Interview scheduling**

![Desktop weekly interview calendar with three fictional appointments and their time slots](demo/interview-schedule-calendar.jpg)

</details>

The screenshots show the running app with fictional data. The resume report and chat response use a local model test fixture.

## Core Features

- **Resume review** supports PDF, DOCX, DOC, and TXT uploads, background analysis, and PDF report export.
- **Mock interviews** support text practice by technical track or job description. Voice practice uses a configured speech provider.
- **Knowledge base and RAG chat** index uploaded documents and stream answers with references to retrieved excerpts.
- **Interview scheduling** tracks appointments, and **provider settings** configure the local application's chat and embedding models.

## Engineering Improvements in This Portfolio Version

| Area | Change and verification |
| --- | --- |
| Concurrent resume uploads | Use the existing unique hash constraint and a row-locked lookup to return the committed resume to duplicate requests. Only the winning insert queues analysis. Each rejected insert attempts to remove its own S3 object. Four simultaneous HTTP uploads verified one resume ID, one retained object, and one initial Redis task. [Upload service](app/src/main/java/interview/guide/modules/resume/service/ResumeUploadService.java) · [Integration tests](app/src/test/java/interview/guide/modules/resume/service/ResumeUploadServiceIntegrationTest.java) |
| Reports, retries, and deletion | Commit the report and completed status in one PostgreSQL transaction under the active attempt lock. Recovery tests cover stale attempts, prior reports remain available after failed reanalysis, and S3 cleanup follows the database delete commit. [Persistence service](app/src/main/java/interview/guide/modules/resume/service/ResumePersistenceService.java) · [Resume browser tests](frontend/e2e/resume-review.spec.ts) |
| Model output validation | Reject malformed JSON, missing fields, invalid score ranges or totals, and invalid suggestions before persisting a report. Exercise both rejected responses and successful retries. [Grading service](app/src/main/java/interview/guide/modules/resume/service/ResumeGradingService.java) · [Grading tests](app/src/test/java/interview/guide/modules/resume/service/ResumeGradingServiceTest.java) |
| Document parsing | Upgrade Tika from 2.9.2 to 3.4.0. Add PDF and DOCX parsing and MIME checks, plus character-budget and timeout regressions. A Compose smoke test also exercised legacy DOC uploads. [Parsing tests](app/src/test/java/interview/guide/infrastructure/file/DocumentParseIntegrationTest.java) |
| Responsive frontend | Keep the Knowledge Chat composer and citations usable across five viewport widths, cancel superseded conversation requests, show linked mock interview counts, and keep late appointments visible in the calendar. [Chat browser tests](frontend/e2e/knowledgebase-chat.spec.ts) · [Calendar browser tests](frontend/e2e/interview-schedule.spec.ts) |
| Docker and CI | Package the English edition for local use, switch RustFS to 1.1.0, bind published ports to loopback, and let Nginx reconnect when the API returns. Adapt the upstream CI to Java 21, validate Compose, and run the full Chromium suite. [Compose](docker-compose.yml) · [CI workflow](.github/workflows/backend-ci.yml) |

## Technology Stack

| Layer | Technologies |
| --- | --- |
| Backend | Java 21, Spring Boot 4.1.0, Spring AI 2.0.0, Gradle 9.6.1 |
| Data and messaging | PostgreSQL 16, pgvector, Flyway, Redis 7, Redis Streams, Redisson 4.0.0 |
| Documents and storage | Apache Tika 3.4.0, RustFS 1.1.0 (S3-compatible), iText 8.0.5 |
| Frontend | React 18.3, TypeScript 5.6, Vite 5.4, Tailwind CSS 4.1 |
| Infrastructure | Docker Compose, Nginx, GitHub Actions |

## Architecture

The API validates uploads, stores originals in RustFS, and commits records to PostgreSQL before submitting background jobs. Redis Streams workers run resume grading and document indexing. Knowledge Chat retrieves passages from pgvector and streams answers with source references.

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

[Backend architecture](ARCHITECTURE.md) covers transaction boundaries, attempt ownership, recovery, and retrieval policy.

## Quick Start

Use a current Docker Desktop release or Docker Engine 28 or later with the `docker compose` plugin. The Docker images supply Java and Node.js. For host builds and tests, install **JDK 21**, **Node.js 24**, and **pnpm 11.25.0**.

1. Clone the repository and create a local copy of the [environment template](.env.example).

   ```sh
   git clone https://github.com/kamingchen-dev/AI-Interview-Assistant-Platform.git
   cd AI-Interview-Assistant-Platform
   test -e .env || cp .env.example .env
   ```

2. Set these values in your local `.env`.

   | Purpose | Settings |
   | --- | --- |
   | Chat and embeddings | `AI_BAILIAN_BASE_URL`, `AI_BAILIAN_API_KEY`, `AI_MODEL`, and `AI_EMBEDDING_MODEL`. Use an OpenAI-compatible `/v1` endpoint and a 1,024-dimensional embedding model. |
   | Database and object storage | `POSTGRES_PASSWORD`, `RUSTFS_ACCESS_KEY`, and `RUSTFS_SECRET_KEY`. Compose supplies the internal PostgreSQL and RustFS endpoints. |
   | Installation secrets | Run `openssl rand -hex 32` twice and use a separate value for each of `APP_AI_CONFIG_ENCRYPTION_KEY` and `RUSTFS_RPC_SECRET`. |

   Docker Desktop containers can reach a model server running on the host at `host.docker.internal`. For voice practice, configure `APP_VOICE_ASR_API_KEY`, `APP_VOICE_TTS_API_KEY`, and the matching `APP_VOICE_ASR_URL` and `APP_VOICE_TTS_URL` as needed.

3. Start the stack and check the API.

   ```sh
   docker compose config --quiet
   docker compose up -d --build --wait
   docker compose ps
   curl --fail --retry 8 --retry-all-errors http://127.0.0.1:8080/actuator/health
   ```

Open [localhost:8088](http://localhost:8088). If you set `WEB_PORT` or `API_PORT`, use the corresponding port in the browser or health check. The default stack publishes both ports on loopback and keeps PostgreSQL, Redis, and RustFS inside the Compose network. Use `docker compose stop` to pause the stack and retain its data.

## Demo Walkthrough

1. In **Resume Review**, upload [Alex Morgan's fictional resume](demo/alex-morgan-resume.txt). Open the completed analysis and select **Export Analysis Report**.
2. In **Knowledge Base**, upload the [Redis Streams study note](demo/redis-streams.md). After indexing, select it in **Knowledge Chat** and ask “When can a worker reclaim an abandoned message?” The sample answer cites the note's 45-second threshold.
3. In **Mock Interview**, choose **Java Backend** and start a text interview. Complete it and open its feedback under **Interview History**.
4. In **Interview Schedule**, add a fictional appointment and reopen it from the calendar.

## Testing and CI

The verified Java 21 run passed **996 backend tests**, with **35 disabled cases skipped**. The frontend passed **34 unit tests**, **37 Chromium E2E tests**, TypeScript checking, and the production build. The [Build and test workflow](.github/workflows/backend-ci.yml) runs the Gradle build, validates Compose, installs the frontend from the frozen lockfile, and runs its build and test suites.

[Testcontainers integration tests](app/src/test/java/interview/guide/modules/resume/service/ResumeUploadServiceIntegrationTest.java) use PostgreSQL, Redis, RustFS, and a local model stub. Browser regressions cover Knowledge Chat at 390, 630, 768, 1024, and 1440 CSS pixels, stale conversation requests, report visibility during failed reanalysis, and evening appointments. A separate Compose run verified resume uploads and PDF export, citation streaming, text interview evaluation, and scheduling against the running app with a local model fixture.

<details>
<summary>Host test and configuration commands</summary>

Run from the repository root with Docker running for the integration cases.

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

Run the focused resume integration regression from the repository root.

```sh
./gradlew :app:test --tests '*ResumeUploadServiceIntegrationTest' --rerun-tasks --no-daemon
```

Validate the templates with disposable placeholders.

```sh
APP_AI_CONFIG_ENCRYPTION_KEY=compose-validation-placeholder \
RUSTFS_RPC_SECRET=compose-validation-placeholder \
  docker compose --env-file .env.example config --quiet

APP_AI_CONFIG_ENCRYPTION_KEY=compose-validation-placeholder \
RUSTFS_RPC_SECRET=compose-validation-placeholder \
  docker compose --env-file .env.example -f docker-compose.dev.yml config --quiet
```

</details>

## Known Limitations

- The application is a trusted single-user demo without an account or ownership layer. Tika parses files in the application process, and configured model providers receive the text needed for AI operations.
- PostgreSQL, Redis, and S3 commit independently. Redis deliveries and model calls can repeat, and uncertain commits or failed object cleanup can require manual reconciliation.
- The release tests use scripted model responses. Real-world model quality and live speech recognition and synthesis remain outside the verified coverage.
- The full ESLint scan reports inherited findings. Vite flags the size of the syntax-highlighting bundle, which loads when a reply contains a code block.

## Upstream Attribution and License

This English-language portfolio adaptation is based on [Snailclimb/interview-guide at `cda5af3bb18f65d1fe7e694f1fcad89eac80ce73`](https://github.com/Snailclimb/interview-guide/tree/cda5af3bb18f65d1fe7e694f1fcad89eac80ce73). The upstream authors and contributors built the original interface, mock interviews, scheduling, and provider settings. The inherited backend includes Tika parsing, embedded-resource filtering and text cleaning, SHA-256 deduplication, Spring AI Advisors and tool calling, Redis Streams processing, and 1,024-dimensional pgvector/HNSW retrieval with query rewriting and dynamic Top-K. The [engineering improvements](#engineering-improvements-in-this-portfolio-version) describe the work added in this edition.

[AGPL-3.0 license](LICENSE) · [Source and copyright notices](NOTICE.md) · [Font licenses](app/src/main/resources/fonts/README.md)

Codex assisted with implementation and verification.
