import { useCallback, useEffect, useRef, useState } from 'react';
import type { BatchUploadAdapter, ProcessingResult } from '../types/batchUpload';
import { STATUS_POLL_INTERVAL_MS } from '../utils/batchUpload';

interface StatusPoll {
  controller: AbortController;
  timer?: ReturnType<typeof setTimeout>;
  failed: boolean;
}

function stopPoll(poll: StatusPoll) {
  poll.controller.abort();
  if (poll.timer) clearTimeout(poll.timer);
}

/** Each document is independently rotated; other documents are being searched when additional/completed. */
export function useBatchStatusPolling(
  trackedIdsKey: string,
  getStatus: BatchUploadAdapter['getStatus'],
  onStatus: (result: ProcessingResult) => void,
) {
  const pollsRef = useRef(new Map<number, StatusPoll>());
  const pausedIdsRef = useRef(new Set<number>());
  const [revision, setRevision] = useState(0);
  const [error, setError] = useState(false);

  const pause = useCallback((id: number) => {
    pausedIdsRef.current.add(id);
    const poll = pollsRef.current.get(id);
    pollsRef.current.delete(id);
    if (poll) stopPoll(poll);
  }, []);

  const resume = useCallback((id: number) => {
    pausedIdsRef.current.delete(id);
    setRevision(current => current + 1);
  }, []);

  useEffect(() => {
    const polls = pollsRef.current;
    const ids = new Set(trackedIdsKey ? trackedIdsKey.split(',').map(Number) : []);
    const publishError = () => setError([...polls.values()].some(poll => poll.failed));

    for (const [id, poll] of polls) {
      if (!ids.has(id)) {
        polls.delete(id);
        stopPoll(poll);
      }
    }
    publishError();

    for (const id of ids) {
      if (polls.has(id) || pausedIdsRef.current.has(id)) continue;
      const poll: StatusPoll = { controller: new AbortController(), failed: false };
      polls.set(id, poll);

      const refresh = async () => {
        let active = true;
        try {
          const result = await getStatus(id, poll.controller.signal);
          // Old responses that arrive after clearing the list, retrying or uninstalling do not cover the new state.
          if (polls.get(id) !== poll) return;
          poll.failed = false;
          onStatus(result);
          active = result.status === 'PENDING' || result.status === 'PROCESSING';
        } catch {
          if (polls.get(id) !== poll) return;
          poll.failed = true;
        }
        if (polls.get(id) !== poll) return;
        publishError();
        if (active) poll.timer = setTimeout(refresh, STATUS_POLL_INTERVAL_MS);
      };
      void refresh();
    }
  }, [trackedIdsKey, getStatus, onStatus, revision]);

  useEffect(() => {
    const polls = pollsRef.current;
    const pausedIds = pausedIdsRef.current;
    return () => {
      polls.forEach(stopPoll);
      polls.clear();
      pausedIds.clear();
    };
  }, []);

  return { error, pause, resume };
}
