import assert from 'node:assert/strict';
import test from 'node:test';
import {
  getVoiceEvaluationPresentation,
  shouldRefreshVoiceEvaluationPresentation,
  VOICE_EVALUATION_RETRY_AFTER_MS,
} from './voiceEvaluationStatus.ts';

const now = new Date('2026-07-27T12:10:00.000Z').getTime();

test('Show clear queues when entering PENDING and not immediately allow duplicate creation', () => {
  assert.deepEqual(getVoiceEvaluationPresentation({
    status: 'PENDING',
    statusUpdatedAt: '2026-07-27T12:09:40.000Z',
    now,
  }), {
    tone: 'loading',
    label: 'Evaluation Queued',
    title: 'Queueing for assessment report',
    description: 'Usually, analysis starts in 10-30 seconds, and you can leave this page first.',
    retryable: false,
    shouldPoll: true,
  });
});

test('PENDING PINDER LAUNCHING & Allow Regeneration', () => {
  assert.deepEqual(getVoiceEvaluationPresentation({
    status: 'PENDING',
    statusUpdatedAt: new Date(now - VOICE_EVALUATION_RETRY_AFTER_MS).toISOString(),
    now,
  }), {
    tone: 'warning',
    label: 'Delay in assessment',
    title: 'Long waiting period for assessment',
    description: 'The task may not be successfully entered into the queue, you can recreate it and the record of the interview that has been kept will not be lost.',
    retryable: true,
    shouldPoll: true,
  });
});

test('PROCESSING and FAILED use different operational hints', () => {
  assert.equal(getVoiceEvaluationPresentation({
    status: 'PROCESSING',
    statusUpdatedAt: null,
    now,
  }).title, 'AI is analyzing this interview.');

  assert.deepEqual(getVoiceEvaluationPresentation({
    status: 'FAILED',
    statusUpdatedAt: null,
    now,
  }), {
    tone: 'error',
    label: 'Generating failed',
    title: 'Failure to generate assessment reports',
    description: 'The interview record is kept and you can regenerate the assessment report.',
    retryable: true,
    shouldPoll: false,
  });
});

test('Only the assessment of activities requires refreshing the waiting time with the round', () => {
  assert.equal(shouldRefreshVoiceEvaluationPresentation('PENDING'), true);
  assert.equal(shouldRefreshVoiceEvaluationPresentation('PROCESSING'), true);
  assert.equal(shouldRefreshVoiceEvaluationPresentation('COMPLETED'), false);
  assert.equal(shouldRefreshVoiceEvaluationPresentation('FAILED'), false);
  assert.equal(shouldRefreshVoiceEvaluationPresentation(null), false);
});
