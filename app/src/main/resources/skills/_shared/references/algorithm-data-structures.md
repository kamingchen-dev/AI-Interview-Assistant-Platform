# Algorithms and Data Structures (Core Reference)

## I. Oral Presentation Standards (Text / Voice Interview)
1. Problem formulation: inputs, outputs, constraints, and objective.
2. Data structure choice: why this structure is preferred over alternatives.
3. Algorithm walkthrough: key steps, state transitions, pruning, or invariants.
4. Complexity: time/space complexity and primary bottlenecks.
5. Edge cases and degradation: empty inputs, duplicates, extreme scales, and worst-case behavior.

## II. Arrays and Linked Lists
- High-frequency patterns: two pointers, sliding window, prefix sums, and in-place manipulation.
- Follow-ups: boundary checks, space optimization, and single-pass traversal.

## III. Hash Tables, Heaps, Stacks, and Queues
- Hash table: deduplication, frequency counting, index mapping, collision handling, and resizing cost.
- Heap: Top-K, running median, k-way merge, focusing on `O(n log k)` optimization.
- Stack: monotonic stack, bracket matching, expression evaluation, and invariant proofs.
- Queue: BFS, deque, sliding window maximum, and monotonic queue validity.

## IV. Trees and Graphs
- Trees: preorder/inorder/postorder traversal, recursion vs. iteration, and BST invariants.
- Graphs: BFS/DFS, shortest paths, topological sort, and union-find (disjoint set).
- Follow-ups: cycle detection, visited-state timing, and complexity analysis.

## V. Dynamic Programming (DP)
- Core: state definition, transition equation, base cases, and iteration order.
- Common pitfalls: missing states, double-counting, and rolling-array overwrite bugs.
- Follow-ups: optimizing from `O(n^2)` to `O(n log n)` where applicable.

## VI. Greedy and Backtracking
- Greedy: proving local optimality implies global optimality via exchange arguments or counterexamples.
- Backtracking: search tree modeling, pruning conditions, deduplication, and worst-case complexity.

## VII. Data Structure Design
- Streaming queries, LRU/LFU caches, delayed task queues, and rate limiters.
- Focus: structure selection, correctness, complexity, and production feasibility.
