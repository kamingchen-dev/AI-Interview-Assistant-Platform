import { useEffect, useState, useRef, useCallback, useMemo } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { AlertCircle, ArrowLeft, RefreshCw } from 'lucide-react';
import { EvaluationStatusResponse, VoiceEvaluationDetail, voiceInterviewApi } from '../api/voiceInterview';
import InterviewDetailPanel from '../components/InterviewDetailPanel';
import type { InterviewDetail } from '../api/history';
import { getVoiceEvaluationPresentation } from './voiceEvaluationStatus.ts';

export default function VoiceInterviewEvaluationPage() {
  const { sessionId } = useParams<{ sessionId: string }>();
  const navigate = useNavigate();
  const [evaluation, setEvaluation] = useState<VoiceEvaluationDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [evaluateStatus, setEvaluateStatus] = useState<string | null>(null);
  const [evaluateStatusUpdatedAt, setEvaluateStatusUpdatedAt] = useState<string | null>(null);
  const [presentationNow, setPresentationNow] = useState(() => Date.now());
  const [error, setError] = useState<string | null>(null);
  const pollingRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    loadEvaluation();
    return () => {
      if (pollingRef.current) {
        clearTimeout(pollingRef.current);
      }
    };
  }, [sessionId]);

  const loadEvaluation = async () => {
    if (!sessionId) return;

    setLoading(true);
    setError(null);

    try {
      const status = await voiceInterviewApi.getEvaluation(parseInt(sessionId));
      handleStatusResponse(status);
    } catch {
      try {
        const status = await voiceInterviewApi.generateEvaluation(parseInt(sessionId));
        handleStatusResponse(status);
      } catch (err) {
        console.error('Failed to trigger evaluation:', err);
        setError('Trigger evaluation failed. Please try again.');
        setLoading(false);
      }
    }
  };

  const handleStatusResponse = (response: EvaluationStatusResponse) => {
    const status = response.evaluateStatus;
    setEvaluateStatus(status);
    setPresentationNow(Date.now());
    setEvaluateStatusUpdatedAt(
      current => response.evaluateStatusUpdatedAt ?? current ?? new Date().toISOString(),
    );

    if (status === 'COMPLETED' && response.evaluation) {
      setEvaluation(response.evaluation);
      setLoading(false);
    } else if (status === 'FAILED') {
      setError('The assessment mission is not complete. Please regenerate.');
      setLoading(false);
    } else {
      startPolling();
    }
  };

  const startPolling = useCallback(() => {
    if (pollingRef.current) {
      clearTimeout(pollingRef.current);
    }

    pollingRef.current = setTimeout(async () => {
      if (!sessionId) return;

      try {
        const response = await voiceInterviewApi.getEvaluation(parseInt(sessionId));
        const status = response.evaluateStatus;
        setEvaluateStatus(status);
        setPresentationNow(Date.now());
        setEvaluateStatusUpdatedAt(
          current => response.evaluateStatusUpdatedAt ?? current ?? new Date().toISOString(),
        );

        if (status === 'COMPLETED' && response.evaluation) {
          setEvaluation(response.evaluation);
          setLoading(false);
        } else if (status === 'FAILED') {
          setError('The assessment mission is not complete. Please regenerate.');
          setLoading(false);
        } else {
          startPolling();
        }
      } catch {
        setError('Failed to get assessment status');
        setLoading(false);
      }
    }, 3000);
  }, [sessionId]);

  const handleRetry = async () => {
    if (!sessionId) return;
    setLoading(true);
    setError(null);
    setEvaluateStatus(null);
    setEvaluateStatusUpdatedAt(new Date().toISOString());
    setPresentationNow(Date.now());

    try {
      const status = await voiceInterviewApi.generateEvaluation(parseInt(sessionId));
      handleStatusResponse(status);
    } catch (err) {
      console.error('Failed to retry evaluation:', err);
      setError('The retry failed. Please try again later.');
      setLoading(false);
    }
  };

  const interviewDetail = useMemo<InterviewDetail | null>(() => {
    if (!evaluation) return null;
    return {
      id: 0,
      sessionId: sessionId!,
      totalQuestions: evaluation.totalQuestions,
      status: 'COMPLETED',
      overallScore: evaluation.overallScore,
      overallFeedback: evaluation.overallFeedback,
      createdAt: '',
      completedAt: '',
      strengths: evaluation.strengths,
      improvements: evaluation.improvements,
      answers: evaluation.answers.map(a => ({
        questionIndex: a.questionIndex,
        question: a.question,
        category: a.category,
        userAnswer: a.userAnswer,
        score: a.score,
        feedback: a.feedback,
        referenceAnswer: a.referenceAnswer ?? undefined,
        keyPoints: a.keyPoints ?? undefined,
        answeredAt: '',
      })),
    };
  }, [evaluation, sessionId]);

  const evaluationPresentation = useMemo(
    () => getVoiceEvaluationPresentation({
      status: evaluateStatus,
      statusUpdatedAt: evaluateStatusUpdatedAt,
      now: presentationNow,
    }),
    [evaluateStatus, evaluateStatusUpdatedAt, presentationNow],
  );

  // Loading state
  if (loading) {
    return (
      <div className="flex items-center justify-center min-h-[50vh]">
        <div className="text-center max-w-md px-6">
          {evaluationPresentation.tone === 'warning' ? (
            <div className="w-12 h-12 rounded-full bg-amber-100 dark:bg-amber-900/30 flex items-center justify-center mx-auto mb-4">
              <AlertCircle className="w-6 h-6 text-amber-600 dark:text-amber-400" />
            </div>
          ) : (
            <div className="w-10 h-10 border-3 border-slate-200 dark:border-slate-700 border-t-primary-500 rounded-full animate-spin mx-auto mb-4" />
          )}
          <p className="text-lg font-medium text-slate-700 dark:text-slate-200">
            {evaluationPresentation.title}
          </p>
          <p className="text-slate-400 text-sm mt-2">
            {evaluationPresentation.description}
          </p>
          <div className="flex items-center gap-3 justify-center mt-6">
            {evaluationPresentation.retryable && (
              <button
                onClick={handleRetry}
                className="px-5 py-2 bg-primary-500 text-white rounded-lg hover:bg-primary-600 flex items-center gap-2"
              >
                <RefreshCw className="w-4 h-4" />
                Regenerate
              </button>
            )}
            <button
              onClick={() => navigate('/interviews')}
              className="px-5 py-2 bg-slate-100 dark:bg-slate-700 text-slate-600 dark:text-slate-300 rounded-lg hover:bg-slate-200 dark:hover:bg-slate-600"
            >
              Return to interview log
            </button>
          </div>
        </div>
      </div>
    );
  }

  // Error state
  if (error && !evaluation) {
    return (
      <div className="flex items-center justify-center min-h-[50vh]">
        <div className="text-center">
          <p className="text-slate-600 dark:text-slate-300 text-lg mb-2">Failure to generate assessment reports</p>
          <p className="text-slate-400 text-sm mb-6">{error}</p>
          <div className="flex items-center gap-3 justify-center">
            <button
              onClick={handleRetry}
              className="px-6 py-2 bg-primary-500 text-white rounded-lg hover:bg-primary-600 flex items-center gap-2"
            >
              <RefreshCw className="w-4 h-4" />
              Regenerate
            </button>
            <button
              onClick={() => navigate('/interviews')}
              className="px-6 py-2 bg-slate-200 dark:bg-slate-700 text-slate-700 dark:text-slate-300 rounded-lg hover:bg-slate-300 dark:hover:bg-slate-600"
            >
              Return List
            </button>
          </div>
        </div>
      </div>
    );
  }

  if (!evaluation || !interviewDetail) {
    return null;
  }

  return (
    <div className="pb-10">
      <div className="max-w-6xl mx-auto">
        <div className="flex items-center gap-3 mb-6">
          <button
            onClick={() => navigate('/interviews')}
            className="p-2 text-slate-400 hover:text-slate-600 hover:bg-slate-100 dark:hover:bg-slate-700 rounded-lg transition-colors"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <div>
            <h1 className="text-xl font-bold text-slate-900 dark:text-white">Interview evaluation report</h1>
            <p className="text-sm text-slate-500 dark:text-slate-400">Voice session ID: {sessionId}</p>
          </div>
        </div>
        <InterviewDetailPanel interview={interviewDetail} />
      </div>
    </div>
  );
}
