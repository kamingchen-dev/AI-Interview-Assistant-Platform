# React frontend

This directory contains the interview, resume, calendar, and knowledge base screens. See the [project setup](../README.md#run-locally) for the full Docker stack.

To develop the frontend against a running backend, use Node.js 24 and pnpm 11.25.0.

```sh
pnpm install --frozen-lockfile
pnpm run dev
```

Vite proxies `/api` and `/ws` to `http://localhost:8080` by default. Set `VITE_API_PROXY_TARGET` if the backend uses a different address.

Use `pnpm run build` to type-check and build the production assets. To run the browser tests locally, install Chromium with `pnpm exec playwright install chromium`, then run `pnpm run test:e2e`.
