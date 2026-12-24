import { expect, test, type Page, type Route } from '@playwright/test';

const fixture = (name: string) => ({
  name,
  mimeType: 'text/plain',
  buffer: Buffer.from(`Knowledge Base Test File ${name}`),
});
const row = (page: Page, name: string) => page.locator('section .divide-y > div')
  .filter({ has: page.getByText(name, { exact: true }) });
const success = (route: Route, data: unknown) => route.fulfill({
  json: { code: 200, message: 'success', data },
});
const uploadResult = (id: number, vectorStatus: string, extra = {}) => ({
  knowledgeBase: { id, name: `Knowledge Base ${id}`, vectorStatus },
  storage: {},
  duplicate: false,
  enqueueAccepted: true,
  message: '',
  ...extra,
});

test('Duplicate files show completed directly, without relying on extra-status queries', async ({ page }) => {
  let queries = 0;
  await page.route('**/api/knowledgebase/upload', route => success(route,
    uploadResult(1, 'COMPLETED', { duplicate: true, enqueueAccepted: false })));
  await page.route('**/api/knowledgebase/1', route => {
    queries++;
    return route.abort();
  });
  await page.goto('/knowledgebase/upload');
  await page.locator('input[type=file]').setInputFiles(fixture('duplicate.txt'));
  await page.getByRole('button', { name: 'Upload 1 File' }).click();
  await expect(row(page, 'duplicate.txt')).toContainText('Complete');
  await expect(row(page, 'duplicate.txt')).toContainText('Existing');
  expect(queries).toBe(0);
});

test('Sending failed to show reasons immediately, re-trying to re-number only', async ({ page }) => {
  let uploads = 0;
  let retries = 0;
  await page.route('**/api/knowledgebase/upload', route => {
    uploads++;
    return success(route, uploadResult(2, 'FAILED', {
      enqueueAccepted: false,
      message: 'File saved, task failed, so you can try again on the management page',
    }));
  });
  await page.route('**/api/knowledgebase/2', route => success(route, {
    id: 2, vectorStatus: retries > 0 ? 'COMPLETED' : 'FAILED', vectorError: 'Queue Not Available',
  }));
  await page.route('**/api/knowledgebase/2/revectorize', route => {
    retries++;
    return success(route, null);
  });
  await page.goto('/knowledgebase/upload');
  await page.locator('input[type=file]').setInputFiles(fixture('enqueue-failed.txt'));
  await page.getByRole('button', { name: 'Upload 1 File' }).click();
  await expect(row(page, 'enqueue-failed.txt')).toContainText('File saved, task failed');
  await row(page, 'enqueue-failed.txt').getByTitle('Reindex').click();
  await expect(row(page, 'enqueue-failed.txt')).toContainText('Complete');
  expect(uploads).toBe(1);
  expect(retries).toBe(1);
});

test('Other files are still independently updated when one status query is not returned, and the additional file is not restarted for query', async ({ page }) => {
  let uploads = 0;
  let slowQueries = 0;
  let releaseSlow!: () => void;
  const slowResponse = new Promise<void>(resolve => { releaseSlow = resolve; });
  await page.route('**/api/knowledgebase/upload', route => success(route,
    uploadResult(++uploads, 'PENDING')));
  await page.route('**/api/knowledgebase/1', async route => {
    slowQueries++;
    await slowResponse;
    await success(route, { id: 1, vectorStatus: 'COMPLETED' });
  });
  await page.route('**/api/knowledgebase/2', route => success(route, {
    id: 2, vectorStatus: 'COMPLETED',
  }));
  try {
    await page.goto('/knowledgebase/upload');
    await page.locator('input[type=file]').setInputFiles(fixture('slow.txt'));
    await page.getByRole('button', { name: 'Upload 1 File' }).click();
    await expect.poll(() => slowQueries).toBe(1);
    await page.locator('input[type=file]').setInputFiles(fixture('fast.txt'));
    await page.getByRole('button', { name: 'Upload 1 File' }).click();
    await expect(row(page, 'fast.txt')).toContainText('Complete');
    await expect(row(page, 'slow.txt')).toContainText('Indexing Queued');
    expect(slowQueries).toBe(1);
    releaseSlow();
    await expect(row(page, 'slow.txt')).toContainText('Complete');
  } finally {
    releaseSlow();
  }
});

test('Open file selection with keyboard', async ({ page }) => {
  await page.goto('/knowledgebase/upload');
  const input = page.locator('input[type=file]');
  await input.focus();
  await expect(input).toBeFocused();
  const fileChooser = page.waitForEvent('filechooser');
  await page.keyboard.press('Enter');
  await (await fileChooser).setFiles(fixture('keyboard.txt'));
  await expect(row(page, 'keyboard.txt')).toContainText('To be submitted');
});

test('Cancel old details queries when re-quantified, old failed response does not cover new state', async ({ page }) => {
  let queries = 0;
  let releaseOld!: () => void;
  const oldResponse = new Promise<void>(resolve => { releaseOld = resolve; });
  await page.route('**/api/knowledgebase/upload', route => success(route,
    uploadResult(3, 'FAILED', { duplicate: true, message: 'Duplicate files detected and returned to existing knowledge base' })));
  await page.route('**/api/knowledgebase/3', async route => {
    queries++;
    if (queries === 1) {
      await oldResponse;
      return success(route, { id: 3, vectorStatus: 'FAILED', vectorError: 'Old reasons for failure' });
    }
    return success(route, { id: 3, vectorStatus: 'COMPLETED' });
  });
  await page.route('**/api/knowledgebase/3/revectorize', route => success(route, null));
  try {
    await page.goto('/knowledgebase/upload');
    await page.locator('input[type=file]').setInputFiles(fixture('retry-vector.txt'));
    await page.getByRole('button', { name: 'Upload 1 File' }).click();
    await expect.poll(() => queries).toBe(1);
    const aborted = page.waitForEvent('requestfailed', request => request.url().endsWith('/api/knowledgebase/3'));
    await row(page, 'retry-vector.txt').getByTitle('Reindex').click();
    await aborted;
    await expect(row(page, 'retry-vector.txt')).toContainText('Complete');
    releaseOld();
    await expect(row(page, 'retry-vector.txt')).not.toContainText('Old reasons for failure');
    expect(queries).toBe(2);
  } finally {
    releaseOld();
  }
});

test('Autorecover and clear hints after brief failed status query', async ({ page }) => {
  let queries = 0;
  await page.route('**/api/knowledgebase/upload', route => success(route, uploadResult(4, 'PENDING')));
  await page.route('**/api/knowledgebase/4', route => {
    queries++;
    if (queries === 1) return route.fulfill({ json: { code: 500, message: 'Not available for the time being', data: null } });
    return success(route, { id: 4, vectorStatus: 'COMPLETED' });
  });
  await page.goto('/knowledgebase/upload');
  await page.locator('input[type=file]').setInputFiles(fixture('recover.txt'));
  await page.getByRole('button', { name: 'Upload 1 File' }).click();
  const notice = page.getByText('Indexing status is temporarily unavailable. Retrying automatically.', { exact: true });
  await expect(notice).toBeVisible();
  await expect(row(page, 'recover.txt')).toContainText('Complete', { timeout: 10000 });
  await expect(notice).toHaveCount(0);
  expect(queries).toBe(2);
});

test('Cancel in-pass queries while emptying the list, preventing old results from restoring removed files', async ({ page }) => {
  let release!: () => void;
  const response = new Promise<void>(resolve => { release = resolve; });
  await page.route('**/api/knowledgebase/upload', route => success(route, uploadResult(5, 'PENDING')));
  await page.route('**/api/knowledgebase/5', async route => {
    await response;
    await success(route, { id: 5, vectorStatus: 'COMPLETED' });
  });
  try {
    await page.goto('/knowledgebase/upload');
    await page.locator('input[type=file]').setInputFiles(fixture('clear.txt'));
    const started = page.waitForRequest('**/api/knowledgebase/5');
    await page.getByRole('button', { name: 'Upload 1 File' }).click();
    await started;
    const aborted = page.waitForEvent('requestfailed', request => request.url().endsWith('/api/knowledgebase/5'));
    await page.getByRole('button', { name: 'Clear List' }).click();
    await aborted;
    release();
    await expect(row(page, 'clear.txt')).toHaveCount(0);
  } finally {
    release();
  }
});

test('Cancel status query after leaving upload page, do not resume old batch after returning', async ({ page }) => {
  let release!: () => void;
  const response = new Promise<void>(resolve => { release = resolve; });
  await page.route('**/api/knowledgebase/list*', route => success(route, []));
  await page.route('**/api/knowledgebase/categories', route => success(route, []));
  await page.route('**/api/knowledgebase/stats', route => success(route, {
    totalCount: 0, totalQuestionCount: 0, totalAccessCount: 0, completedCount: 0, processingCount: 0,
  }));
  await page.route('**/api/knowledgebase/upload', route => success(route, uploadResult(6, 'PENDING')));
  await page.route('**/api/knowledgebase/6', async route => {
    await response;
    await success(route, { id: 6, vectorStatus: 'COMPLETED' });
  });
  try {
    await page.goto('/knowledgebase/upload');
    await page.locator('input[type=file]').setInputFiles(fixture('leave.txt'));
    const started = page.waitForRequest('**/api/knowledgebase/6');
    await page.getByRole('button', { name: 'Upload 1 File' }).click();
    await started;
    const aborted = page.waitForEvent('requestfailed', request => request.url().endsWith('/api/knowledgebase/6'));
    await page.getByRole('button', { name: 'Returns the knowledge base', exact: true }).click();
    await expect(page).toHaveURL(/\/knowledgebase$/);
    await aborted;
    release();
    await page.goBack();
    await expect(page.getByRole('heading', { name: 'Upload Knowledge Base Files', exact: true })).toBeVisible();
    await expect(row(page, 'leave.txt')).toHaveCount(0);
  } finally {
    release();
  }
});
