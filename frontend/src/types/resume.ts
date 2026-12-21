// Type of response for resume analysis
export interface ResumeAnalysisResponse {
  overallScore: number;
  scoreDetail: ScoreDetail;
  summary: string;
  strengths: string[];
  suggestions: Suggestion[];
  originalText: string;
}

// Store Information
export interface StorageInfo {
  fileKey: string;
  fileUrl: string;
  resumeId?: number;
}

// Upload API full response (Association mode: analysis may be empty)
export interface UploadResponse {
  analysis?: ResumeAnalysisResponse;
  resume?: {
    id: number;
    filename: string;
    analyzeStatus: string;
  };
  storage: StorageInfo;
  /** Whether the task is successfully delivered to the anecdote; résumés saved at false but in the state of FAILED, can be retryed */
  enqueueAccepted: boolean;
  duplicate: boolean;
  message: string;
}

export interface ScoreDetail {
  contentScore: number;      // Content (0-25)
  structureScore: number;    // Structure (0-20)
  skillMatchScore: number;   // Skills Match (0-25)
  expressionScore: number;   // Expression of professionalism (0-15)
  projectScore: number;      // Project experience (0-15)
}

export interface Suggestion {
  category: string;         // Category of recommendations
  priority: 'High' | 'Medium' | 'Low';
  issue: string;            // Problem description
  recommendation: string;   // Specific recommendations
}

export interface ApiError {
  error: string;
  detectedType?: string;
  allowedTypes?: string[];
}
