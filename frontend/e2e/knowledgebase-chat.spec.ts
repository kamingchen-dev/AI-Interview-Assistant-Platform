import { expect, test, type Page, type Route } from '@playwright/test';

const timestamp = '2026-01-12T12:00:00Z';
const indexedDocument = {
  id: 11,
  name: 'Redis Streams',
  originalFilename: 'redis-streams.md',
  fileSize: 1048,
  contentType: 'text/markdown',
  uploadedAt: timestamp,
  lastAccessedAt: timestamp,
  accessCount: 0,
  questionCount: 0,
  vectorStatus: 'COMPLETED',
};
const session = {
  id: 21,
  title: 'Redis recovery',
  messageCount: 2,
  knowledgeBaseNames: [indexedDocument.name],
  updatedAt: timestamp,
  isPinned: false,
};
const source = 'redis-streams.md, excerpt 1/1';
const ok = (route: Route, data: unknown) => route.fulfill({ json: { code: 200, message: 'success', data } });

async function loadFixtures(page: Page, reply?: string) {
  await page.route(/\/api\/knowledgebase\/list(?:\?|$)/, route => ok(route, [indexedDocument]));
  await page.route('**/api/rag-chat/sessions', route => ok(route, [session]));
  await page.route(`**/api/rag-chat/sessions/${session.id}`, route => ok(route, {
    id: session.id,
    title: session.title,
    knowledgeBases: [indexedDocument],
    messages: [
      { id: 1, type: 'user', content: 'How do workers reclaim idle entries?', createdAt: timestamp },
      {
        id: 2,
        type: 'assistant',
        content: reply ?? `A worker can use \`XAUTOCLAIM\` after the idle threshold.\n\n**Sources retrieved**\n\n- [S1] ${source}`,
        createdAt: timestamp,
      },
    ],
    createdAt: timestamp,
    updatedAt: timestamp,
  }));
}

test('knowledge chat loads the code highlighter when a saved reply contains a code block', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  const command = 'XACK interviews workers 1660-0';
  await loadFixtures(page, ['```bash', command, '```'].join('\n'));
  await page.goto('/knowledgebase/chat');
  await page.getByRole('button', { name: /^Redis recovery/ }).click();
  const messages = page.getByRole('region', { name: 'Messages' });
  await expect(messages.getByRole('button', { name: 'Copy', exact: true })).toBeVisible();
  await expect(messages.locator('code.language-bash')).toContainText(command);
});

test.describe('conversation timestamps', () => {
  test.use({ timezoneId: 'Asia/Hong_Kong' });

  test('shows the elapsed time when the API server uses a different timezone', async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.clock.setFixedTime(new Date('2026-01-12T12:05:00Z'));
    await loadFixtures(page);
    await page.route('**/api/rag-chat/sessions', route => ok(route, [{
      ...session,
      updatedAt: '2026-01-12T12:00:00',
      updatedAtInstant: timestamp,
    }]));
    await page.goto('/knowledgebase/chat');

    await expect(page.getByRole('button', { name: /^Redis recovery/ })).toContainText('5 min ago');
  });
});

const secondSession = { ...session, id: 22, title: 'PostgreSQL notes', messageCount: 1 };
const secondReply = 'The second conversation keeps its own saved answer.';

async function addSecondConversation(page: Page) {
  await page.route('**/api/rag-chat/sessions', route => ok(route, [session, secondSession]));
  await page.route(`**/api/rag-chat/sessions/${secondSession.id}`, route => ok(route, {
    ...secondSession,
    knowledgeBases: [indexedDocument],
    messages: [{ id: 3, type: 'assistant', content: secondReply, createdAt: timestamp }],
  }));
}

test('opening another conversation cancels the earlier detail request', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await loadFixtures(page);
  await addSecondConversation(page);
  const requested = Promise.withResolvers<void>();
  const release = Promise.withResolvers<void>();
  const oldPath = `/api/rag-chat/sessions/${session.id}`;
  await page.route(`**${oldPath}`, async route => {
    requested.resolve();
    await release.promise;
    await ok(route, { ...session, knowledgeBases: [], messages: [] }).catch(() => {});
  });

  try {
    await page.goto('/knowledgebase/chat');
    const aborted = page.waitForEvent('requestfailed', request => request.url().endsWith(oldPath));
    await page.getByRole('button', { name: /^Redis recovery/ }).click();
    await requested.promise;
    await expect(page.getByRole('status')).toHaveText('Opening conversation…');
    await expect(page.getByRole('textbox', { name: 'Ask a question' })).toBeDisabled();
    await page.getByRole('button', { name: /^PostgreSQL notes/ }).click();
    await aborted;
    await expect(page.getByText(secondReply, { exact: true })).toBeVisible();
    await expect(page.getByRole('status')).toHaveCount(0);
    await expect(page.getByRole('textbox', { name: 'Ask a question' })).toBeEnabled();
  } finally {
    release.resolve();
  }
});

test('switching conversation cancels its old stream and leaves the new answer intact', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await loadFixtures(page);
  await addSecondConversation(page);
  const requested = Promise.withResolvers<void>();
  const release = Promise.withResolvers<void>();
  const streamPath = `/api/rag-chat/sessions/${session.id}/messages/stream`;
  await page.route(`**${streamPath}`, async route => {
    requested.resolve();
    await release.promise;
    await route.fulfill({ contentType: 'text/event-stream', body: 'data: obsolete answer\n\n' }).catch(() => {});
  });

  try {
    await page.goto('/knowledgebase/chat');
    await page.getByRole('button', { name: /^Redis recovery/ }).click();
    const composer = page.getByRole('textbox', { name: 'Ask a question' });
    await expect(composer).toBeEnabled();
    const aborted = page.waitForEvent('requestfailed', request => request.url().endsWith(streamPath));
    await composer.fill('Is this answer only for the first conversation?');
    await composer.press('Enter');
    await requested.promise;
    await page.getByRole('button', { name: /^PostgreSQL notes/ }).click();
    await aborted;
    await expect(page.getByText(secondReply, { exact: true })).toBeVisible();
    await expect(page.getByText('obsolete answer')).toHaveCount(0);
    await expect(composer).toBeEnabled();
  } finally {
    release.resolve();
  }
});

for (const width of [390, 630, 768, 1024, 1440]) {
  test(`knowledge chat keeps messages and composer usable at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: width === 390 ? 844 : 900 });
    await loadFixtures(page);
    const postQuestion = 'How do I acknowledge it?';
    const streamedAnswer = 'Use XACK after processing.';
    await page.route(`**/api/rag-chat/sessions/${session.id}/messages/stream`, route => {
      expect(route.request().postDataJSON()).toEqual({ question: postQuestion });
      return route.fulfill({
        contentType: 'text/event-stream',
        body: `data: ${streamedAnswer}\n\n`,
      });
    });

    await page.goto('/knowledgebase/chat');
    const controls = page.getByRole('group', { name: 'Chat panels' });
    const conversationList = page.getByRole('region', { name: 'Conversations' });
    const documents = page.getByRole('region', { name: 'Documents' });
    const composer = page.getByRole('textbox', { name: 'Ask a question' });

    if (width < 1440) {
      await expect(conversationList).toBeHidden();
      await expect(documents).toBeHidden();
      await expect(composer).toBeDisabled();
      await controls.getByRole('button', { name: 'Documents' }).click();
      await documents.getByRole('checkbox', { name: indexedDocument.name }).check();
      await documents.getByRole('button', { name: 'Close documents' }).click();
      await expect(documents).toBeHidden();
      await expect(composer).toBeEnabled();
      await controls.getByRole('button', { name: 'Conversations' }).click();
    } else {
      await expect(controls).toBeHidden();
      await expect(documents).toBeVisible();
      await documents.getByRole('button', { name: 'Hide documents' }).click();
      await expect(documents).toBeHidden();
      await page.getByRole('button', { name: 'Show documents' }).click();
      await expect(documents).toBeVisible();
    }

    await conversationList.getByRole('button', { name: /^Redis recovery/ }).click();
    if (width < 1440) await expect(conversationList).toBeHidden();
    const sourceText = page.getByRole('region', { name: 'Messages' }).getByText(source, { exact: false });
    await expect(sourceText).toBeInViewport({ ratio: 0.95 });
    await expect(composer).toBeInViewport({ ratio: 0.95 });
    await expect(composer).toBeEnabled();
    await composer.fill(postQuestion);
    await composer.press('Enter');
    await expect(page.getByText(streamedAnswer, { exact: true })).toBeVisible();
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth)).toBe(width);
  });
}
