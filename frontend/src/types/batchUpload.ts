export type ProcessingStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED';
export type BatchUploadStatus = Exclude<ProcessingStatus, 'FAILED'>
  | 'READY' | 'QUEUED' | 'UPLOADING' | 'UPLOAD_FAILED' | 'PROCESS_FAILED';

export interface BatchUploadItem {
  clientId: string;
  file: File;
  customName: string;
  status: BatchUploadStatus;
  entityId?: number;
  duplicate?: boolean;
  error?: string;
  retryAvailableAt?: number;
  /** Check the upload response once if it does not contain details of the failure. */
  needsStatusRefresh?: boolean;
}

export interface FileUploadPolicy {
  extensions: readonly string[];
  maxFileSize: number;
  maxSizeLabel: string;
  formatLabel: string;
}

export interface FileSelectionResult {
  accepted: BatchUploadItem[];
  rejected: string[];
}

export interface ProcessingResult {
  id: number;
  status: ProcessingStatus;
  error?: string | null;
}

export type BatchUploadResult = Pick<BatchUploadItem,
  'status' | 'duplicate' | 'error' | 'needsStatusRefresh'> & { entityId: number };

/** The business adaptor is a stable reference, and no need for profile or knowledge base response structures is required for uploading and scheduling. */
export interface BatchUploadAdapter {
  processLabel: string;
  upload: (file: File, customName?: string) => Promise<BatchUploadResult>;
  getStatus: (id: number, signal: AbortSignal) => Promise<ProcessingResult>;
  retry: (id: number) => Promise<void>;
}
