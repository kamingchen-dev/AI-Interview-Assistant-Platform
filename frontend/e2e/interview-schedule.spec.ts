import { expect, test } from '@playwright/test';

for (const width of [390, 1024]) {
  test(`schedule controls fit and late interviews are visible at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 900 });
    await page.clock.setFixedTime(new Date(2026, 11, 24, 12));
    await page.route('**/api/interview-schedule**', route => route.fulfill({
      json: {
        code: 200,
        message: 'success',
        data: [{
          id: 1,
          companyName: 'Example Night Lab',
          position: 'Java Backend Intern',
          interviewTime: '2026-12-24T22:10:00',
          interviewType: 'VIDEO',
          roundNumber: 1,
          status: 'PENDING',
          createdAt: '2026-12-24T12:00:00',
          updatedAt: '2026-12-24T12:00:00',
        }],
      },
    }));

    await page.goto('/interview-schedule');
    for (const name of ['Previous Page', 'Today', 'Next Page', 'Day View', 'Week View',
      'Month View', 'List', 'Add Interview']) {
      await expect(page.getByRole('button', { name, exact: true })).toBeInViewport({ ratio: 1 });
    }
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth))
      .toBeLessThanOrEqual(width);
    const dayView = page.getByRole('button', { name: 'Day View', exact: true });
    await dayView.press('Enter');
    await expect(dayView).toHaveAttribute('aria-pressed', 'true');
    await expect(page.getByText('Example Night Lab')).toBeVisible();
  });
}
