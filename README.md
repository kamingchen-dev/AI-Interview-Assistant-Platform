# AI Interview Assistant Platform

> A backend-focused AI application built with Spring Boot, Spring AI, PostgreSQL/pgvector and Redis Streams.

This project demonstrates production-oriented Java backend patterns through resume analysis and retrieval-augmented generation (RAG). It emphasizes clear service boundaries, configurable AI integration, asynchronous processing, and reliable task-state management.

## Overview

The application accepts resume uploads and extracts clean text from PDF, DOCX, and TXT files. Spring AI sends the extracted content to an OpenAI-compatible model for structured resume analysis. A separate knowledge-base workflow chunks documents, stores embeddings in PostgreSQL with pgvector, and answers questions through semantic retrieval. Redis Streams moves AI analysis and vectorization out of the HTTP request path and provides retryable asynchronous processing.

## Key Features

### Resume Parsing

- Apache Tika parsing for PDF, DOCX, and TXT uploads
- Reusable text-cleaning pipeline
- SHA-256 file hashing for upload deduplication

### AI Resume Analysis

- Spring AI `ChatClient` with an OpenAI-compatible provider
- Configurable memory, logging, and safeguard Advisors
- External StringTemplate prompts and structured JSON output

### RAG Knowledge Base

- PostgreSQL with the pgvector extension
- Token-based document chunking and batched ingestion
- 1024-dimensional embeddings with an HNSW cosine-distance index
- Knowledge-base-scoped semantic retrieval

### Retrieval Optimization

- Context-aware Query Rewrite with fallback to the original query
- Dynamic Top-K selection based on query length
- Configurable similarity-threshold filtering

### Asynchronous Processing

- Redis Streams for resume analysis and document vectorization
- Consumer groups, pending-message reclaim, bounded retries, and explicit task states

## Architecture

```mermaid
flowchart TD
    Client["Client"] --> API["REST API"]
    API --> Boot["Spring Boot Application"]

    Boot --> Resume["Resume Service"]
    Boot --> AI["AI Service"]
    Boot --> RAG["RAG Service"]
    Boot --> Async["Async Task Service"]

    Resume --> Async
    Async --> Streams["Redis Streams"]
    Streams --> Workers["Analysis and Vectorization Workers"]
    Workers --> AI

    RAG --> VectorDB["PostgreSQL + pgvector"]
    Workers --> VectorDB
```

## Tech Stack

| Technology | Role |
| --- | --- |
| Java 21 | Application language |
| Spring Boot | REST API and application framework |
| Spring AI | Chat and embedding model integration |
| PostgreSQL | Relational persistence |
| pgvector | Vector storage and semantic search |
| Redis | Redis Streams and API rate limiting |
| Apache Tika | Document text extraction |
| Gradle | Build and test automation |
| Docker | Local infrastructure and application packaging |

## Core Backend Flow

### Resume analysis

```text
Resume Upload
  -> Apache Tika Parsing
  -> Text Cleaning
  -> SHA-256 Deduplication
  -> Redis Stream
  -> AI Resume Analysis
  -> Persisted Result and Task Status
```

### Knowledge-base Q&A

```text
Document Upload
  -> Text Chunking
  -> 1024-Dimensional Embeddings
  -> PostgreSQL/pgvector
  -> Query Rewrite
  -> Dynamic Top-K and Similarity Filtering
  -> LLM Response
```

Vector ingestion stages new chunks under a temporary job identifier. The application replaces the active vectors only after every batch has been embedded successfully, preventing partial ingestion from becoming searchable.

## Running Locally

### Prerequisites

- Java 21
- Docker with Docker Compose
- A DashScope API key, or credentials for another configured OpenAI-compatible provider

### Option 1: Run everything with Docker

```bash
cp .env.example .env
```

Set your API key in `.env` without committing the file:

```dotenv
AI_BAILIAN_API_KEY=replace_with_your_api_key
POSTGRES_PASSWORD=replace_with_a_local_password
```

Start the application, PostgreSQL/pgvector, and Redis:

```bash
docker compose up --build
```

The API is available at `http://localhost:8080`. Swagger UI is available at `http://localhost:8080/swagger-ui.html`.

### Option 2: Run the backend with Gradle

Start PostgreSQL/pgvector and Redis:

```bash
docker compose -f docker-compose.dev.yml up -d
```

After configuring `.env`, run the backend:

```bash
./gradlew :app:bootRun
```

Run verification tasks with:

```bash
./gradlew test
./gradlew build
```

## API Examples

Upload a resume for asynchronous analysis:

```bash
curl -X POST http://localhost:8080/api/resumes/upload \
  -F "file=@/path/to/resume.pdf"
```

Upload a knowledge-base document for asynchronous vectorization:

```bash
curl -X POST http://localhost:8080/api/knowledgebase/upload \
  -F "file=@/path/to/document.pdf" \
  -F "name=Backend Engineering Notes" \
  -F "category=engineering"
```

Query one or more vectorized knowledge bases:

```bash
curl -X POST http://localhost:8080/api/knowledgebase/query \
  -H "Content-Type: application/json" \
  -d '{"knowledgeBaseIds":[1],"question":"How does the retry strategy work?"}'
```

Representative read endpoints include:

- `GET /api/resumes`
- `GET /api/resumes/{id}/detail`
- `GET /api/knowledgebase/list`
- `GET /api/knowledgebase/stats`

## Project Scope

This repository intentionally focuses on backend engineering and AI/RAG integration rather than implementing every feature expected from a production interview platform. Authentication, a user-facing frontend, billing, and large-scale deployment infrastructure are outside the current scope.

## Credits

This project is an educational derivative based on the open-source [Snailclimb/interview-guide](https://github.com/Snailclimb/interview-guide) project and has been substantially simplified and refactored for backend engineering study and portfolio demonstration.

The project follows the [AGPL-3.0 license](LICENSE). Original upstream authorship and attribution are preserved; this repository does not claim that the entire original system was authored from scratch.
