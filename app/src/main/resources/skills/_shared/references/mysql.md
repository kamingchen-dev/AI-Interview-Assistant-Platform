# MySQL interview focus

## Index
- B+ Why trees are suitable for disk index (ordered, range query, leaf chain table).
- Overlays the cost of indexes and echo tables, combined indexes with the most left prefix principle and index push-down.
- Indexing failure scenes: Function conversion, invisible type conversion, OR, LIKE prefixing, non-left column.
- EXPLAIN Implementation Plan: type/key/Extra field meaning, in Extra.

## Service and MVCC
- ACID means that the level of segregation of services (RU/RC/RR/SR/SRIALIZABLE) is addressed by each of the issues.
- MySQL defaults RR, InnoDB solves hallucinations through MVCC+Next-Key Lock.
- MVCC Principle: Hide Columns (trx_id/roll_pointer), Undo Log Version Chain, ReadView.
- Reads vs currently in quick copy, while reading currently under RR is still locked in gap.

## Lock mechanism
- Table lock vs line lock, InnoDB line lock (Record/Gap/Next-Key).
- The effect of the intention lock (quick judgement of the table conflict), IS/IX and S/X compatible matrix.
- Death lock detection and avoidance: locking in fixed order, shortening the service, lowering the isolation level.

## Storage Engines and Logs
- InnoDB vs Myisam: Business, locks, external keys, crash recovery.
- Redo Log (WAL,crash-safe) vs Undo Log (MVCC, rollback)vs Binlog (main copy, archive).
- Two-stage assurance of Redo Log consistency with Binlog.

## Performance optimization
- SQL Positioning: slow_query_log, pt-query-digest.
- The partition schematic policy: Vertical split vs horizontal split, ShaldingSphere middle.
- Depth page break optimization: cursor split, delayed association, sub-check primary key.
- Data cold thermal separation, reading and writing separation structure.

## Interview trail template
- What index did SQL take? Can you optimize?
- How do you solve lock conflicts when high-synchronous writings are sent?
- How does the main process proceed from a delay? How does data consistency be guaranteed?
