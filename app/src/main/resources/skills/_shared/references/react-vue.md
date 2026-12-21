# React/Vue Interview Focus (Framework Core + Engineering)

## React Core Mechanism
- Fiber architecture: chain table structure replacements relativities, slicing, time slicing and priority scheduling.
- Virtual DOM: Diff algorithm (constant comparison, Key role), Reconciliation process.
- Hooks Rules: Call in the same order (not called in conditions/cycles), closed traps and solutions.
- Frequent Hooks:`useState`/`useEffect`(depending on arrays)/`useCallback`/`useMemo`/`useRef`/`useContext`.
- `useEffect` vs `useLayoutEffect`: Assemble vs synchronizes, draw before vs draws after.
- React 18 commometric:`useTransition`(non-emergency upgrade downgrade),`useDeferredValue`(Delayed re-rew), Suspense Data Acquisition.

## Nucleus mechanism
- Responsive Principle: Vue 2`Object.defineProperty` Interception of getter/set)vs Vue 3`Proxy` Proxy for all objects.
- Composition API: `ref`/`reactive`/`computed`/`watch`/`watchEffect`, logic combination vs options API is logically dispersed.
- Templates compiled: Templates AST Virtual Dom, Static Uplifting and Patch Marks (Patch Flag).
- Component update particle size: Vue 3 is based on accurate updates based on tracking vs React as a whole re-reflection (need memo/shouldComponentUpdate).
- Vue 3 Edition optimization: Block Tree, hoistStatic, Cache Event Processor.

## Status Management
- React: Context API (lightweight), Redux (unidirectional data stream/reducer/middleware), Zusand (extremely Hook), Jotai/Recoil (atomization).
- Vue: Pinia (officially recommended by Vue 3, TS Friendship, Modularization), Vuex (Vue 2, separation/action).
- Status layer: Component local status vs global shared status vs serviceend status (React Query/TanStack Query).

## Component design
- Component communications: props/emit, provide/inject (cross-tier), event bus, status management.
- Component abstract: HOC vs Render Props vs Hooks (React), Slots vs Activated Area Plug (Vue).
- Controled vs Non-Controled Component: Form Management Policy,`ref` Get examples of DOM/components.
- Performance optimization:`React.memo`/`useMemo`/`useCallback`, Vue `v-once`/`v-memo`, virtual list (act-window/vu-virtual-scroller).

## Route and SSR
- React Router: Statement route, embedded route, route guard, lazy load (`React.lazy` + `Suspense`).
- Vue Router: Dynamic route matching, navigation guard (beforeEach/afterEach), roadways are lazy.
- SSR vs CSR vs SSG: SEO, first screen speed, server cost trade-off.
- Next.js: SSR/SSG/ISR/App Router, Nuxt.js: Serviceend rendering and mixing.
- Hydration: SSR HTML+ Client JS binding event, water infesting does not match (hydration mismatch) check.

## Engineering
- Builder tool: Vite (ESM development server + Rollup build) vs Webpack (loader/plugin ecology).
- Code specifications: ESLint + Prettier, Husky + Lint-staged (pre-submission check).
- Tests: Jest/Vitest (unit test), Reacting Liberty/Vue Tests (component test), Playwright/Cypress (E2E).
- Microfront: Module Federation, qiankun, Single-spa, application of isolation and communication.

## Interview trail template
- What's the Fiber structure of React solve? How is it done?
- Proxy response for Vue 3 and for Vue 2 is a difference in essence?
- How can a big list be perfected by Carton? What is the rationale for virtual lists?
- How's your project status management? What's the problem?
