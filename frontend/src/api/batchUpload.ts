import { knowledgeBaseApi } from './knowledgebase';
import { resumeApi } from './resume';
import { historyApi } from './history';
import type { BatchUploadAdapter } from '../types/batchUpload';
import { getUploadOutcome, normalizeProcessingStatus } from '../utils/batchUpload';

export const knowledgeBaseUploadAdapter: BatchUploadAdapter = {
  processLabel: 'Indexing',
  async upload(file, customName) {
    const result = await knowledgeBaseApi.uploadKnowledgeBase(file, customName);
    if (!result.knowledgeBase?.id) throw new Error('Upload results without a knowledge base ID, please try again');
    return {
      entityId: result.knowledgeBase.id,
      duplicate: result.duplicate,
      ...getUploadOutcome(normalizeProcessingStatus(result.knowledgeBase.vectorStatus),
        result.duplicate ? undefined : result.enqueueAccepted, result.message, 'Indexing'),
    };
  },
  async getStatus(id, signal) {
    const result = await knowledgeBaseApi.getKnowledgeBase(id, signal);
    return { id: result.id, status: result.vectorStatus, error: result.vectorError };
  },
  retry: id => knowledgeBaseApi.revectorize(id),
};

export const resumeUploadAdapter: BatchUploadAdapter = {
  processLabel: 'Analysis',
  async upload(file) {
    const result = await resumeApi.uploadAndAnalyze(file);
    const id = result.resume?.id ?? result.storage?.resumeId;
    if (!id) throw new Error('I.D. is missing from the upload results. Please try again.');
    // Duplicate uploads do not enqueue a task. Their current status comes from the existing resume.
    const status = normalizeProcessingStatus(result.resume?.analyzeStatus,
      result.analysis ? 'COMPLETED' : 'PENDING');
    return {
      entityId: id,
      duplicate: result.duplicate,
      ...getUploadOutcome(status, result.duplicate ? undefined : result.enqueueAccepted, result.message, 'Analysis'),
    };
  },
  async getStatus(id, signal) {
    const result = await historyApi.getResumeDetail(id, signal);
    return {
      id: result.id,
      status: normalizeProcessingStatus(result.analyzeStatus,
        result.analyses?.length ? 'COMPLETED' : 'PENDING'),
      error: result.analyzeError,
    };
  },
  retry: id => historyApi.reanalyze(id),
};
