# High-availability interview focus ( trouble protection + disaster tolerance + observability)

## Error detection switch to main preset
- Heart beat detection: Application layer (HTTP probe) vs TCP layer, time-out threshold and shaking tolerance.
- Main ready switch: Active - Passive (cold/heat)vs Active - Active (double-written + load balance).
- Selection mechanism: Raft/Paxos Consensus, ZooKeeper Temporary Node, etcd Lease.
- Brain fracture protection: Fencing (STONITH)/Arbitration Node/Lase lock, to avoid double master writing.
- Switch window: RTO (recover time target) and RPO (recover point target) works are achieved.

## Limit flow, smelt and downgrade
- Flow limit algorithms: fixed windows (critical sprints), slide windows, sign drums (swipe release), leak drums (slipping output).
- Distributed stream: Redis Lua atomic count + slide window, Sentinel cluster limit mode.
- Melting device mode: ClosedOpenHalf-Open state machine, failure/slow call rate trigger.
- Downgrade policy: returns cache data/default/simplified results, closes non-core functions, manually switches.
- Cascade failure prevention: timeout settings (cont/read), number of re-tests and retreat strategies, perimeter isolation (wild pool/sign mass).

## SLA/SLO and observability
- SLA/SLO/SLI Relationship: SLO is the target (e.g. 99.9 per cent available), SLI is the indicator (delay/ error rate), SLA is the contract.
- Three pillars: Medics (Prometheus + Grafana), Logging (ELK/Laki), Tradeing (Jaeger/SkyWalking).
- Warning design: classification (P0-P3), suppression (consistence/mutualization/routing), OnCall rotation and upgrading.
- Wrong budget: SLO residual budget decision to release rhythm and change risk tolerance.

## Capacity planning and mixing
- Capacity assessment: QPS peak estimation, upper limit of bandwidth/storage/connection, location of resource bottlenecks (CPU/IO/network).
- Pressure measurement methodology: Baseline pressure measurement staircase pressure & limit detection, with attention to long tail delay (P99) rather than average.
- Automatic elasticity: HPA (Kubernetes)/ASG (Cloud Manufacturers), indicator-driven (CPU/defined indicators) scalable.
- Chaos Mesh/Litmus Chaos, failure injection (web delay/node crash/dependency is not available).

## There's plenty of living and suffering in different places.
- Two-time work with the city: two machine rooms are available simultaneously and the database is synchronized across the aircraft room (delay is manageable).
- Multi-task: Modular architecture (user route to fixed units), data synchronization (Canal/Otter/Binlog).
- Globalisation Deployment: DNS on the short route, CDN static resource acceleration, data compliance (GDPR data presence).
- Disaster preparedness exercises: periodical switching exercises, data consistency validation, rollback process validation.

## Interview trail template
- The traffic surges 10 times. Where's your system going? How can we do that?
- How do you feel when the melting is open? Autorestriction or manual?
- How much is your project, SLA? How?
- Did you do the work on the Chaos Project? What resistance?
