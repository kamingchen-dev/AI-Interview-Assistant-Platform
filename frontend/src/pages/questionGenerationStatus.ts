import type {
  QuestionGenStatus,
  QuestionGenStatusResponse,
} from '../api/knowledgebase';

export interface QuestionGenerationNotice {
  tone: 'info' | 'success' | 'warning' | 'error';
  text: string;
}

type NoticeSource = Pick<
  QuestionGenStatusResponse,
  'questionGenStatus' | 'savedCount' | 'skippedCount'
> & Partial<Pick<QuestionGenStatusResponse, 'message' | 'error'>>;

export function isQuestionGenerationActive(status?: QuestionGenStatus | null): boolean {
  return status === 'QUEUED' || status === 'PROCESSING';
}

export function shouldRefreshGeneratedQuestions(
  previousStatus: QuestionGenStatus | null | undefined,
  nextStatus: QuestionGenStatus,
  sameTask: boolean
): boolean {
  return sameTask
    && isQuestionGenerationActive(previousStatus)
    && nextStatus === 'COMPLETED';
}

export function getQuestionGenerationNotice(
  status: NoticeSource
): QuestionGenerationNotice | null {
  switch (status.questionGenStatus) {
    case 'QUEUED':
      return { tone: 'info', text: 'Task has been submitted, waiting to generate the subject...' };
    case 'PROCESSING':
      return { tone: 'info', text: 'Generating a topic, during which the existing topic can continue to be managed...' };
    case 'COMPLETED':
      return {
        tone: status.skippedCount > 0 ? 'warning' : 'success',
        text: status.message
          || `Generated ${status.savedCount} Questions, skip ${status.skippedCount} Title`,
      };
    case 'FAILED':
      return { tone: 'error', text: 'Question generation failed. Try again.' };
    case 'NONE':
    default:
      return null;
  }
}
