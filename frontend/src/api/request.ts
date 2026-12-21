import axios, { AxiosInstance, AxiosRequestConfig } from 'axios';

declare module 'axios' {
  interface AxiosRequestConfig {
    skipResultTransform?: boolean;
  }
}

/**
 * Reciprocal backend response structure
 */
export interface Result<T = unknown> {
  code: number;
  message: string;
  data: T;
}

const SUCCESS_CODE = 200;
const RESULT_BLOB_PARSE_LIMIT = 64 * 1024;

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '';

const instance: AxiosInstance = axios.create({
  baseURL: API_BASE_URL,
  timeout: 60000,
});

function isRecord(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === 'object';
}

export function isResult(value: unknown): value is Result {
  return isRecord(value)
    && typeof value.code === 'number'
    && typeof value.message === 'string';
}

export function getResultError(value: unknown): Error | null {
  if (!isResult(value) || value.code === SUCCESS_CODE) {
    return null;
  }
  return new Error(value.message || 'Request failed');
}

function parseResultText(text: string): Result | null {
  const trimmed = text.trim();
  if (!trimmed.startsWith('{')) {
    return null;
  }

  try {
    const value = JSON.parse(trimmed) as unknown;
    return isResult(value) ? value : null;
  } catch {
    return null;
  }
}

function shouldTryParseBlob(blob: Blob): boolean {
  const type = blob.type.toLowerCase();
  return type.includes('json')
    || type.startsWith('text/')
    || blob.size <= RESULT_BLOB_PARSE_LIMIT;
}

export async function parseResultPayload(payload: unknown): Promise<Result | null> {
  if (isResult(payload)) {
    return payload;
  }

  if (payload instanceof Blob && shouldTryParseBlob(payload)) {
    return parseResultText(await payload.text());
  }

  if (typeof payload === 'string') {
    return parseResultText(payload);
  }

  return null;
}

export async function resolveBlobDownload(blob: Blob): Promise<Blob> {
  const result = await parseResultPayload(blob);
  if (!result) {
    return blob;
  }

  if (result.code !== SUCCESS_CODE) {
    throw new Error(result.message || 'File Download Failed');
  }

  throw new Error(result.message && result.message !== 'success'
    ? result.message
    : 'File download failed: service did not return file content');
}

async function getErrorFromResponseData(data: unknown): Promise<Error | null> {
  const result = await parseResultPayload(data);
  if (!result) {
    return null;
  }

  return new Error(result.message || 'Request failed');
}

/**
 * Response interceptor.
 *
 * Backend agreed: All responses are HTTP 200 + Result
 * - Code = 200 = 200 = successful, returns Data
 * - Code! = 200 = failed, direct message
 */
instance.interceptors.response.use(
  (response) => {
    if (response.config.skipResultTransform) {
      return response;
    }

    const result = response.data as Result;

    // Check whether Result format is
    if (isResult(result)) {
      if (result.code === SUCCESS_CODE) {
        // Success: returns data
        response.data = result.data;
        return response;
      }
      // Failed: Throw directly message
      return Promise.reject(new Error(result.message || 'Request failed'));
    }

    // NonResult format, return directly
    return response;
  },
  async (error) => {
    // Response: Backend returned result (even error)
    if (error.response) {
      const { data, status } = error.response;
      // Try to parse Result formatting
      const responseError = await getErrorFromResponseData(data);
      if (responseError) {
        return Promise.reject(responseError);
      }
      // Errors like gateways and CORS rejections may not use Result, and the status code is kept for positioning.
      const message = status === 403
        ? 'Request denied (HTTP 403). Check the server access and origin settings.'
        : `Request failed (HTTP ${status}). Please try again.`;
      return Promise.reject(new Error(message));
    }

    // No response: real network error or connection reset
    // For uploading files, it may be that the network is timed or the connection is broken, but not necessarily the file size problem
    // Let the backend return the true wrong message, not here to assume
    const config = error.config;
    const isUpload = config && (
      config.url?.includes('/upload') ||
      config.headers?.['Content-Type']?.toString().includes('multipart')
    );

    if (isUpload) {
      // File upload failed and no response was possible because of network timeout or connection disruption
      // Do not assume file size problem, return more common error messages
      return Promise.reject(new Error('Uploading failed. Could be network timeout or connection disruption. Please try again.'));
    }

    // Other network error
    return Promise.reject(new Error('Network connection failed, please check network'));
  }
);

export const request = {
  get<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return instance.get(url, config).then(res => res.data);
  },

  post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return instance.post(url, data, config).then(res => res.data);
  },

  put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return instance.put(url, data, config).then(res => res.data);
  },

  patch<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return instance.patch(url, data, config).then(res => res.data);
  },

  delete<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return instance.delete(url, config).then(res => res.data);
  },

  /**
   * File Upload
   */
  upload<T>(url: string, formData: FormData, config?: AxiosRequestConfig): Promise<T> {
    return instance.post(url, formData, {
      timeout: 300000, // 5 minutes aligned with Nginx proxy_read_timeout
      headers: { 'Content-Type': 'multipart/form-data' },
      ...config,
    }).then(res => res.data);
  },

  /**
   * File download, automatically recognize the Reverse.error returned backend in Blob
   */
  async download(url: string, config?: AxiosRequestConfig): Promise<Blob> {
    const response = await instance.get<Blob>(url, {
      ...config,
      responseType: 'blob',
      skipResultTransform: true,
    });
    return resolveBlobDownload(response.data);
  },

  /**
   * Get original examples (for special scenes as shown below in Blob)
   */
  getInstance(): AxiosInstance {
    return instance;
  },
};

/**
 * Fetch Error Information
 */
export function getErrorMessage(error: unknown): string {
  if (error instanceof Error) {
    return error.message;
  }
  return 'Unknown error';
}

export default request;
