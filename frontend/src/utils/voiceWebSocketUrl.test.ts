import assert from 'node:assert/strict';
import test from 'node:test';
import { buildVoiceWebSocketUrl } from './voiceWebSocketUrl.ts';

test('Development environment with current domain name and port, variable localhost:8080', () => {
  assert.equal(buildVoiceWebSocketUrl(42, '', 'http://127.0.0.1:4186/voice-interview'),
    'ws://127.0.0.1:4186/ws/voice-interview/42');
  assert.equal(buildVoiceWebSocketUrl(42, '', 'http://192.168.1.10:5173/'),
    'ws://192.168.1.10:5173/ws/voice-interview/42');
});

test('HTTPS deployment auto-use WSS', () => {
  assert.equal(buildVoiceWebSocketUrl(42, '', 'https://interview.example/voice-interview'),
    'wss://interview.example/ws/voice-interview/42');
});

test('API address and relative API address are consistent with REST request', () => {
  assert.equal(buildVoiceWebSocketUrl(42, 'https://api.example:8443', 'https://interview.example/'),
    'wss://api.example:8443/ws/voice-interview/42');
  assert.equal(buildVoiceWebSocketUrl(42, '/backend/', 'https://interview.example/voice-interview'),
    'wss://interview.example/backend/ws/voice-interview/42');
  assert.equal(buildVoiceWebSocketUrl(42, 'https://api.example/backend', 'https://interview.example/'),
    'wss://api.example/backend/ws/voice-interview/42');
});
