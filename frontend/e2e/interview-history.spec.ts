import { expect, test } from '@playwright/test';
import type { TextSessionMeta } from '../src/api/interview';

test('interview history displays the average score out of 100', async ({ page }) => {
  const session: TextSessionMeta = {
    sessionId: 'release-score-fixture',
    skillId: 'java-backend',
    difficulty: 'junior',
    resumeId: null,
    totalQuestions: 6,
    status: 'EVALUATED',
    evaluateStatus: 'COMPLETED',
    evaluateError: null,
    overallScore: 80,
    sourceType: 'NORMAL',
    knowledgeBaseId: null,
    createdAt: '2026-12-24T10:00:00',
    completedAt: '2026-12-24T10:30:00',
  };

  await page.route('**/api/interview/skills', route => route.fulfill({
    json: { code: 200, message: 'success', data: [{ id: 'java-backend', name: 'Java Backend' }] },
  }));
  await page.route('**/api/interview/sessions', route => route.fulfill({
    json: { code: 200, message: 'success', data: [session] },
  }));
  await page.route('**/api/voice-interview/sessions*', route => route.fulfill({
    json: { code: 200, message: 'success', data: [] },
  }));

  await page.goto('/interviews');

  const average = page.getByText('Average score', { exact: true });
  await expect(average).toBeVisible();
  await expect(average.locator('..').getByText('80/100', { exact: true })).toBeVisible();
});
