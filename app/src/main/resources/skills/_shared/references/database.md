# Database generic interview focus (relationship + NoSQL selection)

## Service and isolation level
- ACID Meaning: Atomism (Undo Log), Consistency (Constraint and Rules), Separability (lock/MVCC), Persistence (Redo Log).
- Four levels of segregation: unsubmitted reading has been submitted to repeatable stringing, resolving the problem of dirty/non-repeal/phantom reading.
- MVCC Principle: Version chain (hidden column trx_id + roll_point) + ReadView snapshot, ReadView generation timing variance under RC/RR.
- Long-term risk: long lock time, Undo Log expansion, MVCC snapshots are not recoverable.

## Index
- B+ Trees fit for disk index: Ordered, range query, leaf chain table, fan-out tree height and low.
- Overlaying the index avoids returning the table, the joint index is the principle of the left-most prefix, and the index pushes down the table less frequently.
- Indexing is invalid: Function conversion, invisible type conversion, OR condition, LIKE prefixing, non-left column.
- Single index vs Normal index: Query Performance Difference (Chance Buffer), writing scenario selection.

## SQL Optimisation
- EXPLAIN Implementation Plan: type (ref/range/index/all), Key, Crows, Extra (USing index/USing filert/USing temporary).
- SQL positioning:`slow_query_log` + `pt-query-digest`, with a focus on the full-sheet scan and the big results set.
- Depth page speculation: cursor split (WHERE id > last_id), delay association (sub-search primary key).
- Batch optimization: Batch INSERT replacement article by article, INSERT ON DUPLICATE KEY UPDATE.

## Tabulation
- Split vertically (by business module) vs horizontally (by seminal hash/range).
- Tabular key selection: data homogeneity, search path efficiency, and avoidance of cross-sectional queries.
- Distributed main keys: Snowflake, Quarter Mode (Leaf), UUID Performance and Indexing Problems.
- Middle: ShaldingSphere Logical/Physics Map, SQL Rewrite and Route.
- Cross-swap aggregation: memory merge, flow merge, global sorting costs.

## Read/write separation
- Main from copying: Binlog ist/semi-sync copying, main from delayed causes and surveillance.
- Reading and writing separation route: medium (ShardingSphere/ProxySQL)vs application layer notation drive.
- Main response from delay: compulsory reading of the main library, delayed detection and downgrading, parallel replication of optimization.

## NoSQL Selection
- Redis: Cache/meeting/score/distribution locks, data are fully stored and complex queries are not supported.
- MongoDB: Document model, flexible Schema, suitable for unstructured data and fast-tracking.
- Elasticsearch: Full-text search, back-to-back index, log analysis of scenes, high cost of writing.
- HBase/Cassandra: Large Data Width, LSM-Tree, suitable for high-steaking to write and time-series data.
- Option dimensions: data models, reading and writing patterns, consistency requirements, extension methods, transport complexity.

## Interview trail template
- What index did SQL take? Is there room for optimization?
- After the partitions, what do you do with the cross-section Join and the polymer?
- The main one is five seconds late. How do we handle the business?
- Why this NoSQL instead of MySQL? How do you assess the cost and risk of the move?
