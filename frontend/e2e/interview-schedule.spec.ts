import { expect, test } from '@playwright/test';

test('day view shows interviews that run past 22:00', async ({ page }) => {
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
  await page.getByRole('button', { name: 'Day View' }).click();
  await expect(page.getByText('Example Night Lab')).toBeVisible();
});
