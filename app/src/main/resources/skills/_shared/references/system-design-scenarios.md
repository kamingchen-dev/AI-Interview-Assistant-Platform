# System design and scenario (backend universal core version)

## 1. General framework for interviewing questions (to start with)
1. Clarification of constraints: QPS, peak multiples, SLA, data volume, delayed target, consistency level, cost cap.
2. Give the core link: request path, read and write path, critical state, failed path.
3. The final completion details: estimated capacity, surveillance alerts, downgraded head, rollbacks and compensation.

## 2. Standard thinking on high frequency scenario

### Second kill system
- Target: To resist flash floods, avoid oversales, and ensure ultimate consistency.
- Key means: Pre-Limit + Authentication Code/ Appointment Peak + Cache Inventory + Offset List (MQ).
- Consistency: buttons on inventory + orders are timed back; keylines are kept from repeating the entry.
- Risk point: Hot spot Key, cache piercing, news piles, stock recovery failed.

### Short-chain system
- Objective: Short-code unique, highly oriented, statistically accessible.
- Core: Short code generation (part/Hashi+conflict resolution) + Map Storage + Cache Hotspot Short Chain.
- Extension: brush protection, blast protection, obsolete recycling, clicking on the list of steps to the pool.

### Feed Stream (pull model)
- Objective: Low delay, scalable, support for hotspot users.
- Mode: Push mode (read-write-writ-whispering)/pull mode (whispering-whispering)/pull-and-pull-weed (star-to-general user separation).
- Critical: time lines are organized, page-separated cursors, repeat-proof, back-stamp-proof.

### On-site message system
- Message type split: system alert, incident alert, personal letter.
- Core competencies: Unread count, polymer display, read-out state, offline compensation, platinum etc.
- Storage policy: session dimensions and messages are separated, cold thermal layers.

### Postponement Task
- Option: Redis delay queue / MQ delay message / time rotation.
- Key issues: Reliable delivery of tasks, repeated execution protection, cancellation and retesting.
- Project site: Failure to retest ceiling, still letter processing, mission observations (cumber, delay, failure rate).

### Login wind control (password error limit)
- Core: User dimensions fail count + TTL locks the window.
- Key points: Distributed consistent counts, account number counts, wind control threshold gradation (certification code - > temporary lock-> manual verification).
- Audit: Maintenance of key operating logs and alerts.

### Scan login / Third Party Login
- Scan-Link: Status machine (to be cleared-> clean-up to be confirmed-> confirm- login/cancellation/expiration).
- OAuth2: The authorization mode is preferred; short-term Access Token+Refressable Token.
- Security:`state` CSRF, White List of Re-call domain names, one-time code, expired controls.

### Stock-taking / Resource-grabbing and control
- Core objective: The same resource is successfully captured by only one request.
- Achieved: Database only binding + optimistic version number or Redis atomic command/CAS.
- The following are the most important things: equating the key, time-out, and compensation for the rollback.

### UV/PV Statistics
- UV Frequent realization: HyperLogLog (province memory, close to weighting).
- PV: Counters are sufficient; complex scenarios are distributed through the bubble by site/page/time.
- Large-disk links: write to Peaking (MQ)+ offline/premise real-time aggregation.

### To re-recommend (large scale)
- Core: Bullon filter + layer storage (RAM + disk) + bulk astride brusher.
- Focus: Miscalculation control, window phaseout strategy, cold start compatibility.

### RPC Frame Design
- Key components: registration discovery, sequencing protocol, network transmission, load balance, time-consuming re-testing, smelting isolation.
- High availability: request for permission, downgrade strategy, call chain tracking.

### Session Sharing across Nodes
- Recommendation: Centralized session storage (Redis).
- Not recommended: Apply session copy between nodes (depreciated, high maintenance costs).

## 3. Interviewers always ask questions about the list.
1. Why so stratified? Where's the bottleneck first?
2. How do you recover from failure? Who triggers compensation? How do you guard yourself?
3. Which component should be expanded first when the peak is three times higher? On what basis?
4. How do you prove the programme effective? Give core indicators and thresholds.
5. What are your trade-offs principles when consistency and usability conflict?
