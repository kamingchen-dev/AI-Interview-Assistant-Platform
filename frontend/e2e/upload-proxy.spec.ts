import { createServer as createHttpServer, type Server } from 'node:http';
import type { AddressInfo } from 'node:net';
import { expect, test } from '@playwright/test';
import { createServer, type ViteDevServer } from 'vite';

let upstream: Server;
let devServer: ViteDevServer;
let baseURL: string;
let forwardedHeaders: { host?: string; origin?: string };
let rejectUploads = false;

// Use the real Vite proxy to avoid page. root() passing Host/ Origan forwarding and connecting errors.
test.beforeAll(async () => {
  upstream = createHttpServer((req, res) => {
    forwardedHeaders = { host: req.headers.host, origin: req.headers.origin };
    req.resume();
    if (rejectUploads && req.method === 'POST') {
      res.writeHead(403, { 'Content-Type': 'text/plain' });
      res.end('Invalid CORS request');
      return;
    }
    res.setHeader('Content-Type', 'application/json');
    res.end(JSON.stringify({ code: 200, message: 'success', data: {
      resume: { id: 1, analyzeStatus: 'COMPLETED' },
      knowledgeBase: { id: 1, vectorStatus: 'COMPLETED' },
    } }));
  });
  await new Promise<void>(resolve => upstream.listen(0, '127.0.0.1', resolve));
  const port = (upstream.address() as AddressInfo).port;
  devServer = await createServer({
    configFile: './vite.config.ts',
    logLevel: 'silent',
    server: { host: '127.0.0.1', port: 0, open: false,
      proxy: { '/api': { target: `http://127.0.0.1:${port}` } },
    },
  });
  await devServer.listen();
  baseURL = `http://127.0.0.1:${(devServer.httpServer!.address() as AddressInfo).port}`;
});

test.afterAll(async () => {
  await devServer?.close();
  if (upstream?.listening) await new Promise<void>(resolve => upstream.close(() => resolve()));
});

test('Develop proxy to keep host and Origin uploaded from the same source, avoid backend miscalculation over the field', async ({ page, request }) => {
  for (const path of ['/upload', '/knowledgebase/upload']) {
    await page.goto(baseURL + path);
    await page.locator('input[type=file]').setInputFiles({
      name: 'proxy-test.txt', mimeType: 'text/plain', buffer: Buffer.from('Proxy Forward Test'),
    });
    await page.getByRole('button', { name: 'Upload 1 File' }).click();
    await expect(page.getByText('1 completed', { exact: true })).toBeVisible();
    expect(forwardedHeaders.origin).toBe(baseURL);
    expect(forwardedHeaders.host).toBe(new URL(baseURL).host);
  }
  // The true cross-domain source is also maintained as it is, and is still allowed by the existing CORS strategy at the back end.
  await request.post(baseURL + '/api/resumes/upload', { headers: { Origin: 'https://foreign.example' } });
  expect(forwardedHeaders.origin).toBe('https://foreign.example');
  expect(forwardedHeaders.host).toBe(new URL(baseURL).host);
});

test('When backend returns 403 nonResult, two upload pages display the reasons for rejection', async ({ page }) => {
  rejectUploads = true;
  try {
    for (const path of ['/upload', '/knowledgebase/upload']) {
      await page.goto(baseURL + path);
      await page.locator('input[type=file]').setInputFiles({
        name: 'cors-test.txt', mimeType: 'text/plain', buffer: Buffer.from('Cross-domain denied testing'),
      });
      await page.getByRole('button', { name: 'Upload 1 File' }).click();
      await expect(page.getByText('Request denied (HTTP 403). Check the server access and origin settings.', { exact: true })).toBeVisible();
    }
  } finally {
    rejectUploads = false;
  }
});

test('Two upload pages showing clear reasons for service connection failure when backend is not started', async ({ page }) => {
  await new Promise<void>(resolve => upstream.close(() => resolve()));
  for (const path of ['/upload', '/knowledgebase/upload']) {
    await page.goto(baseURL + path);
    await page.locator('input[type=file]').setInputFiles({
      name: 'offline-test.txt', mimeType: 'text/plain', buffer: Buffer.from('Offline service testing'),
    });
    await page.getByRole('button', { name: 'Upload 1 File' }).click();
    await expect(page.getByText('Could not reach the backend service. Start it and try again.', { exact: true })).toBeVisible();
  }
});
