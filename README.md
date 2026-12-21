# AI Interview Assistant Platform

A local interview practice workspace with resume feedback, text and voice mock interviews, and a searchable library of your study materials.

![The English mock interview screen with the Java Backend track selected](demo/mock-interview.jpg)

## What you can do

- **Mock interviews** — Practise in a predefined track or generate topics from a job description. Review scores, feedback, and answer suggestions, and export the report as a PDF.
- **Resume analysis** — Upload a PDF, DOCX, DOC, or TXT resume, track its processing status, and review or export feedback.
- **Knowledge base** — Upload study material, ask questions with streamed answers and source references, or generate practice questions to review and use in a mock interview.
- **Interview calendar** — Create and update interview appointments and track their status in a calendar.

## Run locally

1. Install Docker and Docker Compose v2, then clone the repository.

   ```sh
   git clone https://github.com/kamingchen-dev/AI-Interview-Assistant-Platform.git
   cd AI-Interview-Assistant-Platform
   cp .env.example .env
   ```

2. Fill in `AI_BAILIAN_API_KEY` with your DashScope key. Set `AI_BAILIAN_BASE_URL`, `AI_MODEL`, and `AI_EMBEDDING_MODEL` to values available in your account region. The embedding model must return **1,024 dimensions**. Generate separate values for `APP_AI_CONFIG_ENCRYPTION_KEY` and `RUSTFS_RPC_SECRET` by running `openssl rand -hex 32` twice.

3. Start the stack and open [http://localhost:8088](http://localhost:8088). The first build downloads the Gradle and frontend dependencies.

   ```sh
   docker compose up -d --build
   docker compose ps
   curl -f http://localhost:8080/actuator/health
   ```

   `WEB_PORT` and `API_PORT` in `.env` control the browser and API ports. PostgreSQL, Redis, and RustFS are available on the Compose network. Run `docker compose stop` to stop the services and keep the local data.

For a local OpenAI-compatible server, set `AI_BAILIAN_BASE_URL` to the server's `/v1` URL (use `host.docker.internal` for a host service on Docker Desktop), and set the key and model IDs for that server. The server needs chat completions, JSON object responses for job descriptions, streaming, and 1,024-dimensional embeddings. Re-index existing knowledge bases if you switch embedding models.

Voice interviews need browser microphone permission and a DashScope account with available quotas for **both** real-time speech recognition and synthesis. Set `APP_VOICE_ASR_API_KEY` and `APP_VOICE_TTS_API_KEY` separately in `.env` when using another provider for text. For regional endpoints, set `APP_VOICE_ASR_URL` and `APP_VOICE_TTS_URL`. The browser app is configured for local use on loopback.

## Try it with sample data

1. In **Resume Review**, upload [alex-morgan-resume.txt](demo/alex-morgan-resume.txt). Open the completed analysis and download its PDF.
2. In **Mock Interview**, choose **Java Backend** and start a text interview. Answer the questions and open the report from **Interview History**.
3. In **Knowledge Base**, upload [redis-streams.md](demo/redis-streams.md). When indexing completes, select it in **Knowledge Chat** and ask “When can a worker reclaim an abandoned message?” The file specifies **45 seconds**.
4. In **Interview Schedule**, add an appointment and open it again from the calendar.

## Architecture

| Component | Responsibilities |
| --- | --- |
| React 18, TypeScript, Vite | Interview, resume, calendar, knowledge base, and settings screens |
| Nginx | Serves the React build and proxies HTTP, SSE, and WebSocket traffic |
| Spring Boot 4.1, Java 21, Spring AI | REST API, interview state, structured model responses, and PDF reports |
| PostgreSQL and pgvector | Stores application records and indexes document embeddings for cosine similarity search |
| Redis and Redisson | Redis Streams for background processing and rate limiting for model-backed endpoints |
| RustFS and Apache Tika | S3-compatible document storage and text extraction |

`app/` contains the backend and tests. `frontend/` contains the React application. `docker/` contains the database initialization files, and `demo/` contains fictional sample data.

## Build and test

Run the backend suite with Java 21 and Docker available. The frontend requires Node.js 24 and pnpm 11.25.0.

```sh
./gradlew :app:test --no-daemon
pnpm --dir frontend install --frozen-lockfile
pnpm --dir frontend run build
pnpm --dir frontend exec playwright install chromium
pnpm --dir frontend run test:e2e
```

## License

[AGPL-3.0](LICENSE) · [Notices](NOTICE.md)
