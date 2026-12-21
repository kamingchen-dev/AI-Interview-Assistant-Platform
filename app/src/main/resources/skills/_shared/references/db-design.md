# Focus of interviews for database design (modelling + index + evolution)

## Data modelling and paradigm
- Three paradigms core: 1NF (atomic), 2NF (de-dependent partial), 3NF (de-de-dependent transmission).
- Reverse paradigm design: Redundancy for query performance, applying read-and-write less scenarios (e.g. statistical field redundancy).
- ER Modelling: Entity relationship & properties, one-to-one multi-to-multiple chart structure map.
- Wide table vs narrow table: OLTP inclined narrow table (model), OLAP inclined broad table (star/snowflake model).

## Index Design Policy
- Index selection: High base column priority, differentiation `COUNT(DISTINCT col)/COUNT(*)` Near 1 best.
- Joint index design: Equivalence conditions are listed before, scope conditions are listed after and the leftmost prefix is followed.
- Overwrites the index design: incorporates all columns required for queries into the index and removes the return table.
- Avoid excessive indexing: write costs, storage costs, index maintenance (DMLs need to be updated in sync).

## Cold thermal data stratification
- Cold heat recognition criteria: decline in access time, operational flow (e.g., orders are filed).
- Cold data storage: archive forms, historical library, object storage (OSS/S3), compressed to reduce storage costs.
- Data life cycle management (DLM): TTL expired autocleaning, regularly migrating, partitioning and cutting.
- The strategy for the partition table is: RANGE (by time), LIST (by name), HASH (by hash), and area tailoring and accelerating queries.

## Expansion and migration
- Vertical extension (upgrade hardware) vs horizontal expansion (sniped/distribution table), each bottleneck and cap.
- Smooth extension process: New splits up lined, double-written, historical data migration, consistency check, read down line old fragments.
- Data Migration Tool: Canal Listening Binlog Increment Synchronization, Full + Increment Switching Program.
- Backroll preset: The switch fails quickly to cut back into the old library and to keep the old library read-only window.

## Soft Delete and Audit
- Soft Delete (`is_deleted` Hard delete: Resilient vs storage expansion and query filter.
- Audit field:`created_at`/`updated_at`/`created_by`/`updated_by`, automated filling (MyBatis Interceptor/JPA Auditing).
- Data Version Control: Optimistic Lock Version Number (Standard)`version`) prevent co-location.
- Sensitive data processing: cryptographic storage, de-sensitivity search, compliance removal (GDPR/PIP).

## Interview trail template
- How do you design index and segmentation programs when the order sheet is 100 million?
- You need to add a field to the big table online. How do you stop?
- How can we ensure that queries are not affected during cold heat data migration?
- Have you ever experienced problems with the evolution of data models? How?
