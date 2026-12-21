import assert from 'node:assert/strict';
import test from 'node:test';
import {
  getFollowUpQualityWarning,
  getSelectedCapacity,
  getStrictCapacityMessage,
  hasScoringMaterials,
} from './interviewCapacity.ts';

const options = [
  { followUpCount: 0, availableQuestionCount: 10, selectable: true },
  { followUpCount: 1, availableQuestionCount: 8, selectable: true },
  { followUpCount: 2, availableQuestionCount: 5, selectable: true },
  { followUpCount: 3, availableQuestionCount: 2, selectable: false },
];

test('History allows for the rules of the word, and complete scoring material for both the main question and the question.', () => {
  const complete = { question: 'For example?', referenceAnswer: 'Answer', keyPoints: ['', 'Points'], scoringRubric: 'Share by point' };
  assert.equal(hasScoringMaterials(complete), true);
  assert.equal(hasScoringMaterials({ ...complete, question: '  ' }), false);
  assert.equal(hasScoringMaterials({ ...complete, referenceAnswer: null }), false);
  assert.equal(hasScoringMaterials({ ...complete, keyPoints: ['  '] }), false);
  assert.equal(hasScoringMaterials({ ...complete, scoringRubric: '' }), false);
  assert.equal(hasScoringMaterials({ question: 'Just the subject.' }), false);
});

test('Find backend capacity options based on the number of strict queries', () => {
  assert.deepEqual(getSelectedCapacity(options, 3), options[3]);
  assert.equal(getSelectedCapacity(options, 4), null);
});

test('Insufficient capacity to advise retention of user selection and to indicate the maximum number of rigorous queries available', () => {
  assert.equal(
    getStrictCapacityMessage(options, 3, 5),
    'Only 2 main questions have at least 3 follow-ups. For 5 main questions, choose up to 2 follow-ups each.'
  );
});

test('Not even a zero-challenge configuration is available to send a clear message that the main problem itself is inadequate', () => {
  const insufficientOptions = options.map(option => ({
    ...option,
    availableQuestionCount: Math.min(option.availableQuestionCount, 2),
    selectable: false,
  }));

  assert.equal(
    getStrictCapacityMessage(insufficientOptions, 3, 5),
    'Only 2 main questions have at least 3 follow-ups. '
      + 'Choose fewer main questions or add more to the question bank.'
  );
});

test('Recently generated target to display quality warnings only for under-required topics', () => {
  assert.equal(getFollowUpQualityWarning(1, 2), 'Follow-ups available: 1 of 2 requested');
  assert.equal(getFollowUpQualityWarning(2, 2), null);
  assert.equal(getFollowUpQualityWarning(3, 2), null);
  assert.equal(getFollowUpQualityWarning(0, null), null);
});
