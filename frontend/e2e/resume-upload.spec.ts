import { expect, test, type Page, type Route } from '@playwright/test';

const file = (name: string) => ({ name, mimeType: 'text/plain', buffer: Buffer.from(`Resumes test ${name}`) });
const row = (page: Page, name: string) => page.locator('section .divide-y > div')
  .filter({ has: page.getByText(name, { exact: true }) });
const success = (route: Route, data: unknown) => route.fulfill({ json: { code: 200, message: 'success', data } });
const result = (id: number, analyzeStatus: string, extra = {}) => ({
  resume: { id, filename: 'Resumes. txt', analyzeStatus },
  storage: { resumeId: id }, enqueueAccepted: true, duplicate: false, message: '', ...extra,
});

test('Batch resumes maintain their analytical status, compatible with historical repeats, and retest by analysis stage', async ({ page }) => {
  let uploads = 0;
  let retries = 0;
  await page.route('**/api/resumes/upload', route => {
    uploads++;
    if (uploads === 1) return success(route, result(1, 'PENDING'));
    if (uploads === 2) return success(route, {
      storage: { resumeId: 2 }, analysis: { overallScore: 85 }, duplicate: true, enqueueAccepted: false,
    });
    return success(route, result(3, 'FAILED', { enqueueAccepted: false, message: 'Resume saved, but analysis could not start. Try running it again.' }));
  });
  await page.route('**/api/resumes/1/detail', route => success(route, { id: 1, analyzeStatus: 'COMPLETED' }));
  await page.route('**/api/resumes/3/detail', route => success(route, { id: 3, analyzeStatus: 'COMPLETED' }));
  await page.route('**/api/resumes/3/reanalyze', route => { retries++; return success(route, null); });
  await page.goto('/upload');
  await page.locator('input[type=file]').setInputFiles([file('new.txt'), file('duplicate.txt'), file('failed.txt')]);
  await expect(page.getByRole('textbox')).toHaveCount(0);
  await page.getByRole('button', { name: 'Upload 3 Files' }).click();
  await expect(row(page, 'new.txt')).toContainText('Complete');
  await expect(row(page, 'duplicate.txt')).toContainText('Existing');
  await expect(row(page, 'duplicate.txt')).toContainText('Complete');
  await expect(row(page, 'failed.txt')).toContainText('Resume saved, but analysis could not start. Try running it again.');
  await row(page, 'failed.txt').getByTitle('Reanalyze').click();
  await expect(page.getByText('3 completed', { exact: true })).toBeVisible();
  await expect(page).toHaveURL(/\/upload$/);
  expect(uploads).toBe(3);
  expect(retries).toBe(1);
});

test('Add a double distribution queue during upload, and upload failed to try again separately', async ({ page }) => {
  let active = 0;
  let maxActive = 0;
  let failedOnce = false;
  const starts: number[] = [];
  let release!: () => void;
  const gate = new Promise<void>(resolve => { release = resolve; });
  await page.route('**/api/resumes/upload', async route => {
    const name = route.request().postDataBuffer()!.toString().match(/filename="([^"]+)"/)![1];
    starts.push(Date.now());
    active++;
    maxActive = Math.max(active, maxActive);
    await gate;
    active--;
    if (name === 'retry.txt' && !failedOnce) {
      failedOnce = true;
      return route.fulfill({ json: { code: 8001, message: 'Please try again later.', data: null } });
    }
    return success(route, result(starts.length, 'COMPLETED'));
  });
  try {
    await page.goto('/upload');
    await page.locator('input[type=file]').setInputFiles([file('first.txt'), file('retry.txt'), file('third.txt')]);
    await page.getByRole('button', { name: 'Upload 3 Files' }).click();
    await expect.poll(() => starts.length).toBe(2);
    await expect(row(page, 'third.txt')).toContainText('Waiting for upload');
    await page.locator('input[type=file]').setInputFiles(file('append.txt'));
    await page.getByRole('button', { name: 'Upload 1 File' }).click();
    await expect(row(page, 'append.txt')).toContainText('Waiting for upload');
    expect(starts.length).toBe(2);
    release();
    await expect(row(page, 'retry.txt')).toContainText('Upload failed');
    await expect(row(page, 'retry.txt').getByTitle('2 seconds to retry')).toBeDisabled();
    await expect(row(page, 'append.txt')).toContainText('Complete');
    await row(page, 'retry.txt').getByTitle('Re-upload', { exact: true }).click();
    await expect(page.getByText('4 completed', { exact: true })).toBeVisible();
    expect(starts.length).toBe(5);
    expect(maxActive).toBe(2);
  // Browser-to-Playwright request delivery adds jitter to observed start times.
    for (let i = 1; i < starts.length; i++) {
      expect(starts[i] - starts[i - 1]).toBeGreaterThanOrEqual(300);
    }
  } finally {
    release();
  }
});

test('Resumed 10MB, format and empty files, selected continuously up to 10', async ({ page }) => {
  await page.goto('/upload');
  await page.locator('input[type=file]').setInputFiles([
    { ...file('large.txt'), buffer: Buffer.alloc(10 * 1024 * 1024 + 1) },
    file('unsupported.md'), { ...file('empty.txt'), buffer: Buffer.alloc(0) }, file('valid.txt'),
  ]);
  await expect(page.getByText(/large\.txt \(File exceeds 10MB\)/)).toBeVisible();
  await expect(page.getByText(/unsupported\.md \(Supported formats:/)).toBeVisible();
  await expect(page.getByText(/empty\.txt \(File is empty\)/)).toBeVisible();
  await expect(page.getByRole('heading', { name: 'File List (1/10)' })).toBeVisible();
  await page.locator('input[type=file]').setInputFiles(Array.from({ length: 10 }, (_, i) => file(`${i}.txt`)));
  await expect(page.getByRole('heading', { name: 'File List (10/10)' })).toBeVisible();
  await expect(page.locator('input[type=file]')).toBeDisabled();
  await expect(page.getByText(/9\.txt.*10/)).toBeVisible();
});

test('Slow analysis of queries does not block other resumes, but the failure is due to the details interface', async ({ page }) => {
  let uploads = 0;
  let release!: () => void;
  const gate = new Promise<void>(resolve => { release = resolve; });
  await page.route('**/api/resumes/upload', route => success(route, result(++uploads, 'PENDING')));
  await page.route('**/api/resumes/1/detail', async route => {
    await gate;
    await success(route, { id: 1, analyzeStatus: 'COMPLETED' });
  });
  await page.route('**/api/resumes/2/detail', route => success(route, {
    id: 2, analyzeStatus: 'FAILED', analyzeError: 'Analytical services are not available for the time being',
  }));
  try {
    await page.goto('/upload');
    await page.locator('input[type=file]').setInputFiles([file('slow.txt'), file('failed.txt')]);
    await page.getByRole('button', { name: 'Upload 2 Files' }).click();
    await expect(row(page, 'failed.txt')).toContainText('Analytical services are not available for the time being');
    await expect(row(page, 'slow.txt')).toContainText('Analysis Queued');
    release();
    await expect(row(page, 'slow.txt')).toContainText('Complete');
  } finally {
    release();
  }
});

test('The current state of treatment is respected when historical analysis is available, and the reanalysis failed to try again', async ({ page }) => {
  let retries = 0;
  await page.route('**/api/resumes/upload', route => success(route, result(7, 'FAILED', {
    duplicate: true, enqueueAccepted: false, analysis: { overallScore: 90 },
  })));
  await page.route('**/api/resumes/7/detail', route => success(route, {
    id: 7, analyzeStatus: retries > 1 ? 'COMPLETED' : 'FAILED', analyzeError: 'Current analysis failed',
  }));
  await page.route('**/api/resumes/7/reanalyze', route => {
    retries++;
    return retries === 1
      ? route.fulfill({ json: { code: 8001, message: 'Please try again later.', data: null } })
      : success(route, null);
  });
  await page.goto('/upload');
  await page.locator('input[type=file]').setInputFiles(file('history.txt'));
  await page.getByRole('button', { name: 'Upload 1 File' }).click();
  await expect(row(page, 'history.txt')).toContainText('Current analysis failed');
  await row(page, 'history.txt').getByTitle('Reanalyze').click();
  await expect(row(page, 'history.txt')).toContainText('Please try again later.');
  await row(page, 'history.txt').getByTitle('Reanalyze').click();
  await expect(row(page, 'history.txt')).toContainText('Complete');
});

test('Resumes support keyboard selection and multi-file drag', async ({ page }) => {
  await page.goto('/upload');
  const input = page.getByLabel('Select resume files', { exact: true });
  await input.focus();
  await expect(input).toBeFocused();
  const [chooser] = await Promise.all([page.waitForEvent('filechooser'), input.press('Enter')]);
  await chooser.setFiles(file('keyboard.txt'));
  const dataTransfer = await page.evaluateHandle(() => {
    const data = new DataTransfer();
    data.items.add(new File(['Resumes I'], 'drag-1.txt', { type: 'text/plain' }));
    data.items.add(new File(['Resumes II'], 'drag-2.txt', { type: 'text/plain' }));
    return data;
  });
  await page.locator('label').filter({ has: page.locator('input[type=file]') })
    .dispatchEvent('drop', { dataTransfer });
  await expect(page.getByRole('heading', { name: 'File List (3/10)' })).toBeVisible();
});
