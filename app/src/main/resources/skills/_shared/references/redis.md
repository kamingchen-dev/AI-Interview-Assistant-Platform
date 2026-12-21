# Redis, focus of the interview.

## Data type and scenario
- Five basic types: String/Hash/List/Set/ZSet, bottom coding and application scenarios for each type.
- Special types: Bitmap (active statistics), HyperLogLog (UV weighting), Stream (message queue).
- ZSet Why the bottom is a jump table instead of a red black tree/B+ tree (range query, simple, memory flexibility).

## Eternalization and Thread Model
- RDB(fork + COW)vs AOF (post-writing log, fsync strategy), blending into durability.
- 6.0 First single-line model (avoid lock competition, IO multiple circuit reuse), after 6.0 multi-trace IO (command execution still single-line).

## Production issues
- Cache penetrating (Brun filter/space-value cache), Cache punching (cross-locking/inert-term), Cache avalanche (random expiry/multilevel cache).
- Caches are compatible with databases: delay in double deletion, Canal listening to Binlog, final alignment.

## Distributed locks
- `SET key value NX EX` Essentially achieved, the problem of omission and the release of the Lua atom.
- Redisson re-entry locking (Hash Structure + Lua script), the door dog renewal mechanism.
- Reliability under cluster: Redlock Dispute and Alternative (fencing token).

## Performance optimization
- Pipeline batch reduction RRT, Lua script guarantees atomism.
- BigKey detection and split (redis-rdb-tools, UNLINK is removed).
- HotKey found a dispersion with local cache + hotspots.
- Memory phase-out strategy: allkeys-lru vs volatile-lru, memory debris clean-up.

## Cluster
- Main from reproduction (full + incremental), sentry mode (fault transfer, subjective/objective downlink).
- Cluster mode: 16384 slots, Gossip protocol, reoriented (MOVED/ASK).

## Interview trail template
- If Redis is down, how does business downgrade?
- How do you design a cache structure in a million-degree QPS scenario?
- Big, Key, what if the online cleanup is blocking?
