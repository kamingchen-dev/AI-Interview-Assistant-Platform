import assert from 'node:assert/strict';
import test from 'node:test';

import {
  calculateInterviewStats,
  getKnowledgeBaseInterviewCategoryLabel,
} from './interviewHistoryStats.ts';

const allItems = [
  { status: 'IN_PROGRESS', evaluateStatus: null, overallScore: null },
  { status: 'COMPLETED', evaluateStatus: 'PROCESSING', overallScore: null },
  { status: 'EVALUATED', evaluateStatus: 'COMPLETED', overallScore: 80 },
];

test('Regular interview pages maintained on a full-recorded basis, not affected by current screening results', () => {
  const stats = calculateInterviewStats(allItems, [allItems[2]], false);

  assert.deepEqual(stats, {
    totalCount: 3,
    completedCount: 1,
    averageScore: 80,
  });
});

test('The interviews page of the knowledge base is counted by screening results and the records in the assessment are not counted as completed', () => {
  const filteredItems = [allItems[1], allItems[2]];

  const stats = calculateInterviewStats(allItems, filteredItems, true);

  assert.deepEqual(stats, {
    totalCount: 2,
    completedCount: 1,
    averageScore: 80,
  });
});

test('Knowledge base interviews with no given direction are shown in all directions', () => {
  assert.equal(getKnowledgeBaseInterviewCategoryLabel(null), 'All directions');
  assert.equal(getKnowledgeBaseInterviewCategoryLabel(''), 'All directions');
  assert.equal(getKnowledgeBaseInterviewCategoryLabel('Operating system'), 'Operating system');
});
