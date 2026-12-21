export const VOICE_EVALUATION_RETRY_AFTER_MS = 2 * 60 * 1000;

export type VoiceEvaluationTone = 'loading' | 'warning' | 'error' | 'success';

export interface VoiceEvaluationPresentation {
  tone: VoiceEvaluationTone;
  label: string;
  title: string;
  description: string;
  retryable: boolean;
  shouldPoll: boolean;
}

interface VoiceEvaluationStatusInput {
  status?: string | null;
  statusUpdatedAt?: string | null;
  now?: number;
}

export function shouldRefreshVoiceEvaluationPresentation(
  status?: string | null,
): boolean {
  return status === 'PENDING' || status === 'PROCESSING';
}

function hasWaitedPastRetryThreshold(
  statusUpdatedAt: string | null | undefined,
  now: number,
): boolean {
  if (!statusUpdatedAt) return false;
  const updatedAt = new Date(statusUpdatedAt).getTime();
  return Number.isFinite(updatedAt)
    && now - updatedAt >= VOICE_EVALUATION_RETRY_AFTER_MS;
}

export function getVoiceEvaluationPresentation({
  status,
  statusUpdatedAt,
  now = Date.now(),
}: VoiceEvaluationStatusInput): VoiceEvaluationPresentation {
  if (status === 'FAILED') {
    return {
      tone: 'error',
      label: 'Generating failed',
      title: 'Failure to generate assessment reports',
      description: 'The interview record is kept and you can regenerate the assessment report.',
      retryable: true,
      shouldPoll: false,
    };
  }

  if (status === 'COMPLETED') {
    return {
      tone: 'success',
      label: 'Complete',
      title: 'Assessment reports generated',
      description: 'The results of the interview are ready.',
      retryable: false,
      shouldPoll: false,
    };
  }

  if (status === 'PROCESSING') {
    return {
      tone: 'loading',
      label: 'Evaluating',
      title: 'AI is analyzing this interview.',
      description: 'You can leave this page first if you are completing the performance and improvement proposals.',
      retryable: false,
      shouldPoll: true,
    };
  }

  if (status === 'PENDING' && hasWaitedPastRetryThreshold(statusUpdatedAt, now)) {
    return {
      tone: 'warning',
      label: 'Delay in assessment',
      title: 'Long waiting period for assessment',
      description: 'The task may not be successfully entered into the queue, you can recreate it and the record of the interview that has been kept will not be lost.',
      retryable: true,
      shouldPoll: true,
    };
  }

  return {
    tone: 'loading',
    label: 'Evaluation Queued',
    title: 'Queueing for assessment report',
    description: 'Usually, analysis starts in 10-30 seconds, and you can leave this page first.',
    retryable: false,
    shouldPoll: true,
  };
}
