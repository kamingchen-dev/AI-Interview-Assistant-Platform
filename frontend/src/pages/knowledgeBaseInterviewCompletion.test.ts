import assert from 'node:assert/strict';
import test from 'node:test';

import {
  resolveKnowledgeBaseInterviewCompletion,
} from './knowledgeBaseInterviewCompletion.ts';

test('Assess stay on waiting pages while queued or processed', () => {
  assert.deepEqual(
    resolveKnowledgeBaseInterviewCompletion('PENDING', 1, 'session-1'),
    { kind: 'waiting' },
  );
  assert.deepEqual(
    resolveKnowledgeBaseInterviewCompletion('PROCESSING', 1, 'session-1'),
    { kind: 'waiting' },
  );
});

test('Details of the interview to enter the knowledge base after completion of the assessment', () => {
  assert.deepEqual(
    resolveKnowledgeBaseInterviewCompletion('COMPLETED', 1, 'session-1'),
    {
      kind: 'completed',
      path: '/knowledgebase-interview/1/interviews/session-1',
    },
  );
});

test('Stay on the waiting page after evaluation failed and show failure state', () => {
  assert.deepEqual(
    resolveKnowledgeBaseInterviewCompletion('FAILED', 1, 'session-1'),
    { kind: 'failed' },
  );
});
