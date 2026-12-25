import { expect, test } from '@playwright/test';
import type { TextSessionMeta } from '../src/api/interview';
import type { SessionMeta } from '../src/api/voiceInterview';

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

test('interview history ignores completed unscored voice interviews when averaging scores', async ({ page }) => {
  const textSessions: TextSessionMeta[] = [
    {
      sessionId: 'text-score-80',
      skillId: 'java-backend',
      difficulty: 'mid',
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
    },
    {
      sessionId: 'text-score-90',
      skillId: 'java-backend',
      difficulty: 'mid',
      resumeId: null,
      totalQuestions: 6,
      status: 'EVALUATED',
      evaluateStatus: 'COMPLETED',
      evaluateError: null,
      overallScore: 90,
      sourceType: 'NORMAL',
      knowledgeBaseId: null,
      createdAt: '2026-12-24T12:00:00',
      completedAt: '2026-12-24T12:30:00',
    },
  ];
  const voiceSessions: SessionMeta[] = [
    {
      sessionId: 42,
      roleType: 'java-backend',
      status: 'COMPLETED',
      currentPhase: 'END',
      createdAt: '2026-12-24T14:00:00',
      updatedAt: '2026-12-24T14:25:00',
      actualDuration: 1500,
      messageCount: 12,
      evaluateStatus: 'COMPLETED',
    },
  ];

  await page.route('**/api/interview/skills', route => route.fulfill({
    json: { code: 200, message: 'success', data: [{ id: 'java-backend', name: 'Java Backend' }] },
  }));
  await page.route('**/api/interview/sessions', route => route.fulfill({
    json: { code: 200, message: 'success', data: textSessions },
  }));
  await page.route('**/api/voice-interview/sessions*', route => route.fulfill({
    json: { code: 200, message: 'success', data: voiceSessions },
  }));

  await page.goto('/interviews');

  const complete = page.getByText('Complete', { exact: true }).first();
  await expect(complete.locator('..').getByText('3', { exact: true })).toBeVisible();

  const average = page.getByText('Average score', { exact: true });
  await expect(average).toBeVisible();
  await expect(average.locator('..').getByText('85/100', { exact: true })).toBeVisible();
});

test('score trend chart tooltips format scores as /100 instead of min', async ({ page }) => {
  const kbSession: TextSessionMeta = {
    sessionId: 'kb-trend-85',
    skillId: 'java-backend',
    difficulty: 'mid',
    resumeId: null,
    totalQuestions: 5,
    status: 'EVALUATED',
    evaluateStatus: 'COMPLETED',
    evaluateError: null,
    overallScore: 85,
    sourceType: 'KNOWLEDGE_BASE',
    knowledgeBaseId: 7,
    createdAt: '2026-12-24T10:00:00',
    completedAt: '2026-12-24T10:20:00',
  };

  await page.route('**/api/interview/skills', route => route.fulfill({
    json: { code: 200, message: 'success', data: [{ id: 'java-backend', name: 'Java Backend' }] },
  }));
  await page.route('**/api/interview/sessions', route => route.fulfill({
    json: { code: 200, message: 'success', data: [kbSession] },
  }));
  await page.route('**/api/voice-interview/sessions*', route => route.fulfill({
    json: { code: 200, message: 'success', data: [] },
  }));

  await page.goto('/knowledgebase-interview/7/interviews');

  const kbDot = page.locator('.recharts-line-dots .recharts-dot').first();
  await expect(kbDot).toBeVisible();
  await kbDot.hover({ force: true });
  const kbTooltip = page.locator('.recharts-tooltip-wrapper');
  await expect(kbTooltip).toContainText('85/100');
  await expect(kbTooltip).not.toContainText('85 min');

  await page.route('**/api/resumes/1/detail', route => route.fulfill({
    json: {
      code: 200,
      message: 'success',
      data: {
        id: 1,
        filename: 'alex-morgan-resume.txt',
        fileSize: 1024,
        contentType: 'text/plain',
        uploadedAt: '2026-12-24T10:00:00Z',
        accessCount: 1,
        resumeText: 'Sample resume',
        analyzeStatus: 'COMPLETED',
        analyzeError: null,
        analyses: [],
        interviews: [
          {
            id: 11,
            sessionId: 'resume-trend-88',
            totalQuestions: 6,
            status: 'EVALUATED',
            evaluateStatus: 'COMPLETED',
            evaluateError: null,
            overallScore: 88,
            createdAt: '2026-12-24T11:00:00',
            completedAt: '2026-12-24T11:25:00',
          },
        ],
      },
    },
  }));

  await page.goto('/history/1');
  await page.getByRole('button', { name: /Interview History/i }).click();

  const resumeDot = page.locator('.recharts-line-dots .recharts-dot').first();
  await expect(resumeDot).toBeVisible();
  await resumeDot.hover({ force: true });
  const resumeTooltip = page.locator('.recharts-tooltip-wrapper');
  await expect(resumeTooltip).toContainText('88/100');
  await expect(resumeTooltip).not.toContainText('88 min');
});
