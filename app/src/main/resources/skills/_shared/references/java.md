# Java interview focus (basic + assembly + simultaneous distribution + JVM)

## Foundation concepts
- JVM/JDK/JRE difference, bytes code with "compose+interpretation" execution model, AOT vs JIT.
- 8 Basic types and packaging, automatically packed/deposited with Integer Cache.
- `==` vs `equals()`, `hashCode()` with `equals()` Consistency constraints.
- Method reloads vs rewrite, static and dynamic assignment.
- Interface vs Abstract class, the impact of Java 8+default method.
- Deep copy vs shallow copy, sequenced scheme.

## String
- The principle of non-transformation (final byte []), safety and performance effects.
- String constant pool:`intern()`- optimal preparation period,`new String("abc")` Creates the number of objects.
- `String` vs `StringBuilder` vs `StringBuffer`.

## Pool Frame
- List: ArrayList (dynamic array, expansion 1.5 times) vs LinkedList (two-way chain table), RandomAccess tag.
- Map: The bottom of Hashmap (array + chain table + red black trees), load factors and enlargement, and the linear insecurity scenario.
- HashMap length is a secondary dimension of 2 with multiple threads of dead loops.
- Concurent HashMap: JDK 7 paragraph lock vs JDK 8 CAS+synchronized, Key/value is not null.
- Set: HashSet (based on HashMap), LinkedHashSet, TreeSet (red black trees).
- Queue: Blocking Queuee interface, ArrayBlocing Queue vs LinkedBlocing Queueue.
- Fail-fast vs fail-safe mechanism.

## Together.
- Line life cycle and state conversion, context-to-face cost.
- Death locks: conditions, testing (jstack/arthuras), prevention strategies.
- JMM: Visibility, Order, Happens-before; volatile guarantees visibility + prohibits reordering but does not guarantee atomism.
- The synchronized bottom principle (Monitor), the upgrade of the lock (lightly weighed) and the abandonment of the lock.
- Reentrant Lock vs synchronized: Disruptable, fair lock, Condition, timeout.
- CAS and ABA problem, Atomic principle.
- Thread pool: core parameters (corePoolSize/maxPoolSize/queue/handler), rejection strategy, dynamic configuration.
- AQS Rationale (state + CLH queue), Semaphore/CountDownLatch/CyclicBarrier.
- (b) ThreadLocal: Rationale, memory leaks and weak references, translineal transmission (Transmittable ThreadLocal).
- CompletableFuture: Arrange, exception, custom thread pool.
- Virtual Thread (Java 21): Use and schedule model.

## JVM
- Time-of-operation data area: stack/stack/methodology area/metaspace/programme counter/direct memory.
- Object creation process, memory layout, access to location (direct pointer for the handle vs).
- GC Judgement: Quote Count vs. Achievability Analysis; four references (strong/soft/weak/inflexible).
- GC algorithm: Mark-clean, copy, mark-package, collection in generational form.
- Waste collectors: Serial — Parallel — CMS — G1 — ZGC, with respective scenarios.
- G1 Recovery process (Young GC/Mixed GC), ZGC Color Pointers and Readable Barriers.
- • Modeling and breaking of parents (SPI, OSGi, linear context loader).
- OOM Check: Heap Dump, jmap/jstat/arthuras, GC Log Analysis.

## Interview trail template
- How does the bottom of this mechanism work? What are the performance costs?
- What is the problem in a multi-line environment? How can we ensure that the route is safe?
- Where does this mechanism come from in the framework Spring/MyBatis?
- How do you check out OOM/GC on the line? How do you adjust the parameters?
