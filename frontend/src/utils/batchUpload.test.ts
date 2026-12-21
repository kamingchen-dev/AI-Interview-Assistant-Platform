import assert from 'node:assert/strict';
import test from 'node:test';

import {
  canRetryUpload,
  KNOWLEDGE_BASE_FILE_POLICY,
  RESUME_FILE_POLICY,
  getFileIdentity,
  MAX_BATCH_FILES,
  MAX_CONCURRENT_UPLOADS,
  RateLimitedUploadQueue,
  selectUploadFiles,
  toBatchUploadStatus,
  UPLOAD_RETRY_COOLDOWN_MS,
  UPLOAD_START_INTERVAL_MS,
  validateUploadFile,
} from './batchUpload.ts';

const delay = (milliseconds: number) => new Promise(resolve => setTimeout(resolve, milliseconds));
const file = (name: string, size = 1024, lastModified = 1) => (
  { name, size, lastModified } as File
);

test('File verification limit format, empty file and 50MB size', () => {
  assert.equal(validateUploadFile(file('guide.pdf'), KNOWLEDGE_BASE_FILE_POLICY), null);
  assert.equal(validateUploadFile(file('guide.MD'), KNOWLEDGE_BASE_FILE_POLICY), null);
  assert.equal(validateUploadFile(file('empty.txt', 0), KNOWLEDGE_BASE_FILE_POLICY), 'File is empty');
  assert.equal(validateUploadFile(file('large.docx', 50 * 1024 * 1024 + 1), KNOWLEDGE_BASE_FILE_POLICY), 'File exceeds 50MB');
  assert.equal(validateUploadFile(file('archive.zip'), KNOWLEDGE_BASE_FILE_POLICY), 'Supported formats: PDF, DOCX, DOC, TXT, MD');
});

test('Select the common list to weigh up to 10 files on a continuous basis', () => {
  const firstSelection = selectUploadFiles([], [file('guide.pdf')], KNOWLEDGE_BASE_FILE_POLICY, 1);
  const secondSelection = selectUploadFiles(firstSelection.accepted, [
    file('guide.pdf'),
    ...Array.from({ length: 10 }, (_, index) => file(`${index}.txt`, 1024, index + 2)),
  ], KNOWLEDGE_BASE_FILE_POLICY, 2);

  assert.equal(firstSelection.accepted[0]?.status, 'READY');
  assert.equal(secondSelection.accepted.length, MAX_BATCH_FILES - 1);
  assert.match(secondSelection.rejected[0]!, /already selected/);
  assert.match(secondSelection.rejected[secondSelection.rejected.length - 1]!, /maximum 10 files per batch/);
  assert.equal(getFileIdentity(file('guide.pdf')), getFileIdentity(file('guide.pdf')));
});

test('Share queues to limit the simultaneous distribution, send rhythm and receive additional tasks in operation', async () => {
  const queue = new RateLimitedUploadQueue(MAX_CONCURRENT_UPLOADS, 25);
  const starts: number[] = [];
  const order: string[] = [];
  let active = 0;
  let maximumActive = 0;
  const task = (clientId: string) => async () => {
    starts.push(Date.now());
    order.push(clientId);
    active += 1;
    maximumActive = Math.max(maximumActive, active);
    await delay(70);
    active -= 1;
  };

  queue.enqueue('1', task('1'));
  queue.enqueue('2', task('2'));
  queue.enqueue('3', task('3'));
  await delay(10);
  assert.equal(queue.enqueue('4', task('4')), true);
  assert.equal(queue.enqueue('4', task('duplicate')), false);
  await queue.whenIdle();

  assert.equal(maximumActive, MAX_CONCURRENT_UPLOADS);
  assert.deepEqual(order, ['1', '2', '3', '4']);
  starts.slice(1).forEach((startedAt, index) => {
    assert.ok(startedAt - starts[index]! >= 20);
  });
  queue.dispose();
});

test('A single failure does not interrupt the follow-up task in the queue.', async () => {
  const queue = new RateLimitedUploadQueue(1, 0);
  const completed: string[] = [];

  queue.enqueue('failed', async () => {
    throw new Error('Upload failed');
  });
  queue.enqueue('completed', async () => {
    completed.push('completed');
  });
  await queue.whenIdle();

  assert.deepEqual(completed, ['completed']);
  queue.dispose();
});

test('Upload and Quantification Status, Production Restrictions Maintain Independence', () => {
  assert.equal(toBatchUploadStatus('PENDING'), 'PENDING');
  assert.equal(toBatchUploadStatus('PROCESSING'), 'PROCESSING');
  assert.equal(toBatchUploadStatus('COMPLETED'), 'COMPLETED');
  assert.equal(toBatchUploadStatus('FAILED'), 'PROCESS_FAILED');
  assert.equal(UPLOAD_START_INTERVAL_MS, 500);
  assert.equal(UPLOAD_RETRY_COOLDOWN_MS, 2000);
  assert.equal(canRetryUpload({ status: 'UPLOAD_FAILED', retryAvailableAt: 3000 }, 2999), false);
  assert.equal(canRetryUpload({ status: 'UPLOAD_FAILED', retryAvailableAt: 3000 }, 3000), true);
});


test('Reuse same checker for resumes, but retain 10MB and self-format limits', () => {
  assert.equal(validateUploadFile(file('resume.pdf', 10 * 1024 * 1024), RESUME_FILE_POLICY), null);
  assert.equal(validateUploadFile(file('resume.pdf', 10 * 1024 * 1024 + 1), RESUME_FILE_POLICY), 'File exceeds 10MB');
  assert.equal(validateUploadFile(file('resume.md'), RESUME_FILE_POLICY), 'Supported formats: PDF, DOCX, DOC, TXT');
  assert.equal(validateUploadFile(file('resume.doc'), RESUME_FILE_POLICY), null);
});
