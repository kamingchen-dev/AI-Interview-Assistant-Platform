# Network and operating systems (backend interview core)

## TCP/ HTTP HF point
- TCP shakes hands three times and waved four times, TIME_WAIT meanings and optimizes boundaries.
- The causes and solutions for the glue/package (length field, separator, fixed package length).
- HTTP1.1/2 Difference: Connection to reuse, team blockage, head compression.
- HTTPS Handhake Process: Certificate Validation, Key Consultation, session reuse.

## And the hair and thread model.
- Process/line difference, user state and kernel conversion costs.
- Line pool parameters: core threads, queues, rejection strategies, monitoring indicators.
- Optimizing locks: pessimistic locks/optimistic locks, CASs, spins, locks upgrades.

## Memory with I/O
- JVM memory area, GC pause impact on interface delay.
- A scenario for the application of the zero copy, mmap, sendfile.
- Reactor model differs from synchronised block model.

## Interview trail template
- Why not this? What is the bottom price?
- Where would the bottlenecks first appear if the number of connections/flows doubled?
- How can we downgrade and restore when network tremors occur or when the thread pool is full?
