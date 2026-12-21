# Focus of distributed system interviews

## Fundamental theory
- CAP Theories: Three cannot be shared and network partitions are bound to exist in a trade-off.
- BASE Theory: Basic availability, soft state, ultimate consistency, compared to ACID.
- Coherent models: strong consistency, monologue, causal consistency, ultimate consistency.

## Consensus algorithm
- Paxs: Basic Paxs role (Proposer/Acceptor/Learner) and two-stage process.
- Raft: Leader elections (term + log comparison), log reproduction, security assurance.
- ZAB: Same as Raft, ZXID structure (epoch +couter).

## Distributed locks
- Redis distributed lock:`SET NX EX` + Lua released, Redisson can relock with the door dog.
- ZooKeeper distribution lock: Temporary order nodes, Watcher mechanism, flock effects avoided.
- Option: Performance is first for Redis, reliability for ZK.

## Distributive services
- 2PC: Preparation for submission, simultaneous blocking and single point malfunction.
- TCC:Try/Conform/Cancel, processing of empty rollbacks and stubbles.
- SAGA: Compensation is being made to vs in reverse, for long-term purposes.
- Seeata AT mode: global lock + one stage submission + two phase rollback.

## Distributed ID
- Snowflake: 64 bit structure, clock echo problem and solution.
- UUID, database self-increment, and the positive comparison of the mode of paragraph (Leaf).

## API Gateway with RPC
- Gateway core functions: route, characterization, flow restrictions, smelting, observable.
- HTTP vs RPC: Agreed expenses, service governance, cross-language, applicable scenes.
- Dubbo Architecture: Provider/Consumer/Registry/Monitor, Load Balance Strategy.

## Harshi.
- Virtual nodes resolve the data tilt, minimize data migration when adding/remobilizing nodes.

## Interview trail template
- When the network partitions happen, your system chooses to protect CP or AP? Why?
- How can you compensate for the failure of distributional services?
- How to design a distributed ID generation service that supports millions of QPS?
