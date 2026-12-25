# System Design and Production Scenarios (Backend Core)

## 1. General Framework for System Design Interviews
1. Clarify constraints: QPS, peak multipliers, SLA, data volume, latency targets, consistency level, and cost caps.
2. Walk through core paths: request flow, read/write paths, critical state transitions, and failure paths.
3. Cover operational details: capacity estimation, monitoring/alerts, graceful degradation, rollback, and compensation.

## 2. High-Frequency Backend Scenarios

### Flash-Sale (Seckill) System
- Objective: absorb traffic spikes, prevent overselling, and ensure eventual consistency.
- Core techniques: pre-filtering + rate limiting + cached inventory (Redis/Lua) + async order queue (MQ).
- Consistency: inventory pre-decrement + order expiration rollback; idempotency keys prevent duplicate orders.
- Risks: hot keys, cache penetration, message backlog, and failed stock recovery.

### URL Shortener
- Objective: unique short codes, low-latency redirects, and click analytics.
- Core: short code generation (ID allocation / hashing + collision handling) + persistent mapping + hot-link caching.
- Extensions: abuse protection, rate limiting, TTL expiration, and async click aggregation.

### Feed Timeline (Push / Pull Hybrid)
- Objective: low latency, scalability, and support for celebrity/high-fanout accounts.
- Modes: fan-out on write (push), fan-out on read (pull), and hybrid (push for normal users, pull for high-fanout accounts).
- Essentials: chronological ordering, cursor pagination, deduplication, and backfill handling.

### In-App Notification / Messaging System
- Message categories: system announcements, event alerts, and direct messages.
- Core capabilities: unread counters, aggregated views, read receipts, offline delivery compensation, and idempotency.
- Storage strategy: separate conversation metadata from message bodies, with hot/cold tiering.

### Delayed Tasks
- Options: Redis delayed queues / MQ delayed messages / timing wheels.
- Key concerns: reliable delivery, duplicate-execution protection, cancellation, and retries.
- Production hardening: bounded retry limits, dead-letter queue handling, and observability (backlog, lag, failure rate).

### Login Risk Control (Password Failure Throttling)
- Core: per-user failure counter + TTL lockout window.
- Essentials: distributed atomic counters, per-account and per-IP rules, tiered controls (CAPTCHA -> temporary lock -> manual review).
- Auditing: structured security logs and anomaly alerts.

### QR Code / OAuth2 Login
- QR login state machine: pending -> scanned (awaiting confirmation) -> confirmed / canceled / expired.
- OAuth2: authorization code flow; short-lived access token + refresh token rotation.
- Security: `state` CSRF validation, redirect URI allowlist, single-use authorization codes, and strict expiration.

### Inventory / Resource Contention Control
- Core objective: guarantee only one competing request acquires a scarce resource.
- Implementation: DB unique constraint + optimistic versioning, or Redis atomic scripts / CAS.
- Essentials: idempotency keys, timeouts, and compensation on rollback.

### UV / PV Analytics
- UV estimation: HyperLogLog (memory-efficient approximate cardinality).
- PV counting: atomic counters; aggregate by site/page/time bucket for high-volume workloads.
- Write path: buffer bursts with MQ + async batch persistence / real-time stream aggregation.

### Large-Scale Deduplication
- Core: Bloom filter + tiered storage (in-memory + disk) + batched lookups.
- Focus: false-positive bounds, sliding-window eviction, and cold-start compatibility.

### RPC Framework Design
- Key components: service discovery, serialization, network transport, load balancing, timeouts/retries, and circuit breaking.
- High availability: rate limiting, graceful degradation, and distributed tracing.

### Cross-Node Session Sharing
- Recommendation: centralized session storage (Redis).
- Avoid: peer-to-peer session replication across nodes (high network/maintenance overhead).

## 3. Common Interviewer Follow-Ups
1. Why split the architecture into these layers? Where does the first bottleneck appear?
2. How do you recover from partial failures? What triggers compensation and guarantees idempotency?
3. Which component should scale first under a 3x traffic spike, and based on what metrics?
4. How do you verify the design works? Name concrete metrics and thresholds.
5. How do you trade off consistency vs. availability when they conflict?
