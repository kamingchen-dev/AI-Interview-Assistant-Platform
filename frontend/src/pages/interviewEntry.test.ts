import assert from 'node:assert/strict';
import test from 'node:test';

import {resolveInterviewEntry} from './interviewEntry.ts';
import {ROUTE_PATTERNS, ROUTES} from '../constants/routes.ts';

test('Use original ID when retrying the entrance', () => {
  assert.deepEqual(resolveInterviewEntry('session-42'), {
    type: 'resume',
    sessionId: 'session-42',
  });
});

test('Create a new session when no session is available at the new entry', () => {
  assert.deepEqual(resolveInterviewEntry(undefined), {type: 'create'});
});

test('Text interview dynamic route constructed by a unified constant', () => {
  assert.equal(ROUTES.interviewCreate('request-1'), '/interview/create/request-1');
  assert.equal(ROUTES.interviewSession('session-1'), '/interview/session/session-1');
  assert.equal(ROUTE_PATTERNS.interviewCreate, 'interview/create/:requestId');
  assert.equal(ROUTE_PATTERNS.interviewSession, 'interview/session/:activeSessionId');
});
