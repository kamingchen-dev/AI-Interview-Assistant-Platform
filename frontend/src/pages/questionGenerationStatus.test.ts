import assert from 'node:assert/strict';
import test from 'node:test';
import {
  getQuestionGenerationNotice,
  isQuestionGenerationActive,
  shouldRefreshGeneratedQuestions,
} from './questionGenerationStatus.ts';

test('QUEUED and PROCESSING are active generation states', () => {
  assert.equal(isQuestionGenerationActive('QUEUED'), true);
  assert.equal(isQuestionGenerationActive('PROCESSING'), true);
  assert.equal(isQuestionGenerationActive('COMPLETED'), false);
  assert.equal(isQuestionGenerationActive('FAILED'), false);
});

test('Refresh the title only when tracking active tasks into COMPLETED', () => {
  assert.equal(shouldRefreshGeneratedQuestions('PROCESSING', 'COMPLETED', true), true);
  assert.equal(shouldRefreshGeneratedQuestions('QUEUED', 'COMPLETED', true), true);
  assert.equal(shouldRefreshGeneratedQuestions('COMPLETED', 'COMPLETED', true), false);
  assert.equal(shouldRefreshGeneratedQuestions('PROCESSING', 'COMPLETED', false), false);
  assert.equal(shouldRefreshGeneratedQuestions(null, 'COMPLETED', true), false);
});

test('Statetip does not expose the backend abnormal details', () => {
  assert.deepEqual(getQuestionGenerationNotice({
    questionGenStatus: 'FAILED',
    message: null,
    error: 'Database connection failed',
    savedCount: 0,
    skippedCount: 0,
  }), {
    tone: 'error',
    text: 'Question generation failed. Try again.',
  });
});
