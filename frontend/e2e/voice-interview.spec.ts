import { expect, test } from '@playwright/test';

const SESSION_ID = 42;
const USER_SUBTITLE = 'I\'m in charge of the design of the order system.';
const AI_FOLLOW_UP = 'Please specify how you handle duplicate submissions.';
const NEXT_USER_SUBTITLE = 'I\'ll use the single index guarantee for this round.';

test.describe('Voice Interview', () => {
  test.beforeEach(async ({ page }) => {
    await page.route('https://cdn.jsdelivr.net/**', route => route.abort());

    await page.addInitScript(() => {
      type SocketMessage = {
        type: string;
        action?: string;
        data?: Record<string, unknown>;
      };

      class FakeWebSocket extends EventTarget {
        static readonly CONNECTING = 0;
        static readonly OPEN = 1;
        static readonly CLOSING = 2;
        static readonly CLOSED = 3;
        readonly CONNECTING = FakeWebSocket.CONNECTING;
        readonly OPEN = FakeWebSocket.OPEN;
        readonly CLOSING = FakeWebSocket.CLOSING;
        readonly CLOSED = FakeWebSocket.CLOSED;
        readyState = FakeWebSocket.CONNECTING;
        onopen: ((event: Event) => void) | null = null;
        onmessage: ((event: MessageEvent<string>) => void) | null = null;
        onclose: ((event: CloseEvent) => void) | null = null;
        onerror: ((event: Event) => void) | null = null;

        constructor(_url: string) {
          super();
          (window as Window & { __voiceTestReceive?: (payload: unknown) => void })
            .__voiceTestReceive = payload => this.receive(payload);
          window.setTimeout(() => {
            this.readyState = FakeWebSocket.OPEN;
            this.onopen?.(new Event('open'));
            this.receive({ type: 'control', action: 'asr_ready' });
          }, 0);
        }

        send(payload: string) {
          const message = JSON.parse(payload) as SocketMessage;
          const sent = ((window as Window & { __voiceTestSentMessages?: SocketMessage[] })
            .__voiceTestSentMessages ??= []);
          sent.push(message);

          if (message.type === 'audio') {
            this.receive({ type: 'subtitle', text: 'I\'m in charge of the design of the order system.', isFinal: false });
          }
          if (message.type === 'control' && message.action === 'submit') {
            this.receive({ type: 'audio', data: '', text: 'Please specify how you handle duplicate submissions.' });
          }
        }

        close() {
          this.readyState = FakeWebSocket.CLOSED;
          this.onclose?.({ code: 1000, wasClean: true } as CloseEvent);
        }

        private receive(payload: unknown) {
          this.onmessage?.(new MessageEvent('message', { data: JSON.stringify(payload) }));
        }
      }

      Object.assign(FakeWebSocket, {
        CONNECTING: FakeWebSocket.CONNECTING,
        OPEN: FakeWebSocket.OPEN,
        CLOSING: FakeWebSocket.CLOSING,
        CLOSED: FakeWebSocket.CLOSED,
      });
      window.WebSocket = FakeWebSocket as unknown as typeof WebSocket;
      window.vad = {
        MicVAD: {
          new: async () => ({
            start: async () => undefined,
            pause: () => undefined,
            destroy: () => undefined,
          }),
        },
      };
    });

    await page.route('**/api/interview/skills', async route => {
      await route.fulfill({
        contentType: 'application/json',
        body: JSON.stringify({
          code: 200,
          message: 'success',
          data: [{ id: 'java-backend', name: 'Java Backend', description: '', categories: [], isPreset: true, sourceJd: null }],
        }),
      });
    });
    await page.route('**/api/voice-interview/sessions', async route => {
      if (route.request().method() !== 'POST') return route.fallback();
      await route.fulfill({
        contentType: 'application/json',
        body: JSON.stringify({
          code: 200,
          message: 'success',
          data: {
            sessionId: 42,
            roleType: 'JAVA_BACKEND',
            currentPhase: 'TECH',
            status: 'IN_PROGRESS',
            startTime: '2026-08-03T00:00:00Z',
            plannedDuration: 15,
            webSocketUrl: 'ws://voice-test.local/42',
          },
        }),
      });
    });
    await page.route(`**/api/voice-interview/sessions/${SESSION_ID}/end`, async route => {
      await route.fulfill({ contentType: 'application/json', body: JSON.stringify({ code: 200, message: 'success', data: {} }) });
    });
  });

  test('Send virtual microphone audio to the server and display subtitles and AI queries', async ({ page }) => {
    await page.goto('/voice-interview?skillId=java-backend&duration=15');

    const recordButton = page.getByTestId('voice-recorder-toggle');
    await expect(recordButton).toBeEnabled();
    await recordButton.click();

    await expect(page.getByTestId('voice-current-user-text')).toHaveText(USER_SUBTITLE);
    await page.getByTestId('voice-submit-answer').click();
    await expect(page.getByTestId('voice-current-ai-text')).toHaveText(AI_FOLLOW_UP);

    await expect.poll(async () => page.evaluate(() =>
      (window as Window & { __voiceTestSentMessages?: { type: string }[] }).__voiceTestSentMessages
        ?.some(message => message.type === 'audio') ?? false,
    )).toBe(true);
  });

  test('The last round of subtitles that is late for submission will not pollute the next round of responses.', async ({ page }) => {
    await page.goto('/voice-interview?skillId=java-backend&duration=15');

    const recordButton = page.getByTestId('voice-recorder-toggle');
    await expect(recordButton).toBeEnabled();
    await recordButton.click();
    await expect(page.getByTestId('voice-current-user-text')).toHaveText(USER_SUBTITLE);

    await page.getByTestId('voice-submit-answer').click();
    await expect(page.getByTestId('voice-current-ai-text')).toHaveText(AI_FOLLOW_UP);
    await page.evaluate((lateText) => {
      (window as Window & { __voiceTestReceive?: (payload: unknown) => void })
        .__voiceTestReceive?.({ type: 'subtitle', text: lateText, isFinal: false });
    }, USER_SUBTITLE);

    await expect(page.getByTestId('voice-current-ai-text')).not.toBeVisible({ timeout: 5_000 });
    await expect(page.getByTestId('voice-current-user-text')).not.toBeVisible();

    await page.evaluate((nextText) => {
      (window as Window & { __voiceTestReceive?: (payload: unknown) => void })
        .__voiceTestReceive?.({ type: 'subtitle', text: nextText, isFinal: false });
    }, NEXT_USER_SUBTITLE);
    await expect(page.getByTestId('voice-current-user-text')).toHaveText(NEXT_USER_SUBTITLE);
    await expect(page.getByTestId('voice-submit-answer')).toBeEnabled();
    await page.getByTestId('voice-submit-answer').click();

    await expect.poll(async () => page.evaluate((nextText) =>
      (window as Window & {
        __voiceTestSentMessages?: { type: string; action?: string; data?: { text?: string } }[];
      }).__voiceTestSentMessages?.some(message =>
        message.type === 'control' && message.action === 'submit' && message.data?.text === nextText
      ) ?? false,
    NEXT_USER_SUBTITLE)).toBe(true);
  });

  test('Return to the interview log page after the interview', async ({ page }) => {
    await page.goto('/voice-interview?skillId=java-backend&duration=15');

    await page.getByTestId('voice-end-interview').click();
    await expect(page).toHaveURL(/\/interviews$/);
  });
});
