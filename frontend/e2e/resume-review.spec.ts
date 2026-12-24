import { expect, test } from '@playwright/test';

const resume = {
  fileSize: 1024,
  uploadedAt: '2026-01-12T12:00:00Z',
  accessCount: 1,
  latestScore: 85,
  analyzeStatus: 'COMPLETED',
};

test('resume rows show actual mock interview counts and retain analysis status', async ({ page }) => {
  await page.setViewportSize({ width: 630, height: 900 });
  await page.route('**/api/resumes', route => route.fulfill({
    json: {
      code: 200,
      message: 'success',
      data: [
        { ...resume, id: 1, filename: 'new.txt', interviewCount: 0 },
        { ...resume, id: 2, filename: 'one.txt', interviewCount: 1 },
        { ...resume, id: 3, filename: 'several.txt', interviewCount: 3, analyzeStatus: 'FAILED' },
      ],
    },
  }));
  await page.goto('/history');
  const menu = page.getByRole('button', { name: 'Menu' });
  await menu.click();
  const navigation = page.getByRole('navigation', { name: 'Main navigation' });
  await expect(navigation.getByRole('link', { name: /Resume Review/ })).toHaveAttribute('aria-current', 'page');
  await menu.press('Escape');
  await expect(navigation).toBeHidden();

  const rows = page.getByRole('row');
  await expect(rows.filter({ hasText: 'new.txt' }).getByText('Not started', { exact: true })).toBeVisible();
  await expect(rows.filter({ hasText: 'one.txt' }).getByText('1 interview', { exact: true })).toBeVisible();
  await expect(rows.filter({ hasText: 'several.txt' }).getByText('3 interviews', { exact: true })).toBeVisible();
  const failedStatus = rows.filter({ hasText: 'several.txt' })
    .getByText('Analysis Failed', { exact: true }).filter({ visible: true });
  await expect(failedStatus).toBeVisible();
  await expect(page.getByText('Scheduled', { exact: true })).toHaveCount(0);
  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth)).toBe(630);
});

test('resume review distinguishes a load failure from an empty search', async ({ page }) => {
  let failing = true;
  await page.route('**/api/resumes', route => failing
    ? route.fulfill({ status: 503, json: { message: 'Unavailable' } })
    : route.fulfill({ json: { code: 200, message: 'success', data: [{ ...resume, id: 1, filename: 'resume.txt', interviewCount: 0 }] } }));
  await page.goto('/history');
  await expect(page.getByRole('alert')).toContainText('Could not load resumes');
  await expect(page.getByText('No resumes yet', { exact: true })).toHaveCount(0);

  failing = false;
  await page.getByRole('button', { name: 'Try again' }).click();
  await expect(page.getByRole('button', { name: 'resume.txt' })).toBeVisible();
  await page.getByRole('searchbox', { name: 'Search resumes' }).fill('other');
  await expect(page.getByRole('heading', { name: 'No matching resumes' })).toBeVisible();
});

test('the last saved resume report stays available during and after a failed retry', async ({ page }) => {
  await page.clock.install();
  let analyzeStatus = 'PROCESSING';
  await page.route('**/api/resumes/1/detail', route => route.fulfill({
    json: {
      code: 200,
      message: 'success',
      data: {
        ...resume,
        id: 1,
        filename: 'sample.txt',
        contentType: 'text/plain',
        resumeText: 'Sample resume',
        analyzeStatus,
        analyzeError: analyzeStatus === 'FAILED' ? 'Model response was invalid.' : null,
        interviews: [],
        analyses: [{
          id: 2, overallScore: 0, contentScore: 0, projectScore: 0, skillMatchScore: 0,
          structureScore: 0, expressionScore: 0, analyzedAt: '2026-01-12T12:00:00Z',
          summary: 'Previous report with a valid zero score.', strengths: [], suggestions: [],
        }],
      },
    },
  }));
  await page.goto('/history/1');
  await expect(page.getByRole('status')).toContainText('Your last saved report is shown below.');
  await expect(page.getByText('Previous report with a valid zero score.')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Export Analysis Report' })).toBeEnabled();
  await expect(page.getByRole('button', { name: 'Reanalyze' })).toBeDisabled();

  analyzeStatus = 'FAILED';
  await page.clock.fastForward(5_000);
  await expect(page.getByRole('alert')).toContainText('Model response was invalid.');
  await expect(page.getByText('Previous report with a valid zero score.')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Export Analysis Report' })).toBeEnabled();
  await expect(page.getByRole('button', { name: 'Reanalyze' })).toBeEnabled();
});
