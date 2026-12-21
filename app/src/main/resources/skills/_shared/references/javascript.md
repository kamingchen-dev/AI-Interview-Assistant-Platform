# JavaScript interview focus (basic + asymmetric + engineering)

## Type and Field
- 8 data types (7 original + Object),`typeof null === "object"` History.
- `let`/`const` vs `var`: block-level field, temporary dead zone (TDZ), variable enhancement differences.
- Role chains: The word-based fields (static), where engines search for identifiers from one layer to the other.
- Closed package: Function tied to the typographical environment, classic scene (twitchproof/flow/private variable/Corisification) and memory risk.

## Prototype and succession
- Prototype chain:`__proto__` vs `prototype`, attribute search up the prototype chain.
- `Object.create()` vs `new`: Directly specify the executory of the prototype vs construction function.
- `class` Syntax:`extends`/`super` The bottom level is still based on the prototype chain,`static` The methodology cannot be inherited to the example.
- `Object.setPrototypeOf` Performance issues, recommended `Object.create` Substitution.

## Step programming
- Event loop: sequence of execution of macro tasks (settimeout/setInterval/I/O) with microtasks (Promise.then/MutationObserver).
- Promise: pending & Fullfilled/rejected, chain calls and misbunking,`Promise.all` vs `Promise.allSettled` vs `Promise.race`.
- `async/await`: Grammar sugar, unusual `try/catch` Catch, parallel scene still needs `Promise.all`.
- `async` Simultaneous trap in function: string `await` vs Parallel `Promise.all`, performance differences.

## ES6+ Core characteristics
- Disassembles the enablers (groups/objects/default values), expands/remains operators.
- Arrow function: No `this`/`arguments`/`prototype`, is not suitable as a construction function.
- `Symbol`: unique identifier,`Symbol.iterator` with `for...of` Agreement.
- `Map`/`Set`/`WeakMap`/`WeakSet`: Compared to the application of Object/Array.
- `Proxy`/`Reflect`: meta-programming base, the core of the Vue 3 response principle.

## DOM and BOM
- DOM Operating Costs: Reorder (Layout) and Rewrite (Paint), Batch Update (Batch Update)`DocumentFragment`The blog is a blog by the Global Voices user.
- Event model: capture of target bubbles,`addEventListener` Third parameter, event commission.
- `requestAnimationFrame` vs `setTimeout`: Synchronize with the screen refresher rate to avoid the frame dropping.

## Modularization and engineering
- CommonJS (`require`/`module.exports`, sync-load)vs ES Modeles(`import`/`export`, static analysis.
- The Tree-shaking rationale: ES Modeles static structure makes the compilation period determinative.
- `package.json` Dependency management:`dependencies` vs `devDependencies`, semantic version (semver).
- Type Type Type Type System: Interface/Plus/Combined Type/Typist, not related to running time.

## Interview trail template
- Where do you use the closed bags for the actual project? Have you ever seen a memory leak?
- Can you give us a complicated picture of the sequence of the mission and the microtask?
- What happens when there's no link in the Promise chain?
- ComonJS and ES Modeles can mix? How do you handle the packing tools?
