import assert from 'node:assert/strict';
import test from 'node:test';
import { filterQuestions, retainSelectedIds } from './questionFilters.ts';

const draft = {
  id: 1,
  status: 'DRAFT' as const,
  category: 'Database',
  difficulty: 'mid',
  question: 'How can delays be reduced?',
  referenceAnswer: 'Use Redis cache',
  scoringRubric: 'Consistency: 100 points',
  topicSummary: 'Hotspot Data',
  sourceContext: 'Only original text is available',
};
const questions = [
  draft,
  { ...draft, id: 2, status: 'ACTIVE' as const, referenceAnswer: null, scoringRubric: null },
  { ...draft, id: 3, category: 'Network', difficulty: 'junior', topicSummary: null },
];

test('Match key words with five fields, ignore case and top-tail spaces, and keep the order of the original', () => {
  const ids = (keyword: string) => filterQuestions(questions, { keyword }).map(q => q.id);
  assert.deepEqual(ids('Delay'), [1, 2, 3]);
  assert.deepEqual(ids('  rEDis '), [1, 3]);
  assert.deepEqual(ids('Consistency'), [1, 3]);
  assert.deepEqual(ids('Hotspot'), [1, 2]);
  assert.deepEqual(ids('Network'), [3]);
  assert.deepEqual(ids('Original text only'), []);
  assert.deepEqual(ids('   '), [1, 2, 3]);
});

test('Status, direction, difficulty in using accurate matching and cross-referencing keywords', () => {
  const filters = { status: 'DRAFT' as const, difficulty: ' mid ', category: 'Database', keyword: 'Delay' };
  assert.deepEqual(filterQuestions(questions, filters), [draft]);
  assert.deepEqual(filterQuestions(questions, { ...filters, category: 'Data' }), []);
  assert.deepEqual(filterQuestions(questions, { ...filters, difficulty: 'junior' }), []);
  assert.deepEqual(filterQuestions(questions, { ...filters, keyword: 'Network' }), []);
});

test('Keep cross-page selection, refresh and remove deleted and moved filter scopes', () => {
  const selected = new Set([1, 2, 3, 4]);
  const drafts = filterQuestions(questions, { status: 'DRAFT' });
  assert.deepEqual(retainSelectedIds(selected, drafts), new Set([1, 3]));
  assert.deepEqual(retainSelectedIds(selected, []), new Set());
  assert.equal(selected.size, 4);
});

test('Batch operation returns with only the failed theme that is still selected, and the old selection is not restored after the filter is switched', () => {
  const failures = [{ id: 2 }, { id: 3 }];
  assert.deepEqual(retainSelectedIds(new Set([1, 2]), failures), new Set([2]));
  assert.deepEqual(retainSelectedIds(new Set(), failures), new Set());
});
