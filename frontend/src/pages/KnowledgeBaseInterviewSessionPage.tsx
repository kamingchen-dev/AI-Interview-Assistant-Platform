import { useEffect, useState } from 'react';
import { Navigate, useLocation, useNavigate, useParams } from 'react-router-dom';
import { AlertCircle, Loader2 } from 'lucide-react';
import { historyApi } from '../api/history';
import { interviewApi } from '../api/interview';
import Interview from './InterviewPage';
import { resolveKnowledgeBaseInterviewCompletion } from './knowledgeBaseInterviewCompletion';

interface SessionLocationState {
  knowledgeBaseId?: number;
}

export default function KnowledgeBaseInterviewSessionPage() {
  const { sessionId } = useParams<{ sessionId: string }>();
  const navigate = useNavigate();
  const location = useLocation();
  const stateKbId = (location.state as SessionLocationState | undefined)?.knowledgeBaseId;
  const [kbId, setKbId] = useState<number | undefined>(stateKbId);
  const [awaitingEvaluation, setAwaitingEvaluation] = useState(false);
  const [evaluationError, setEvaluationError] = useState('');

  useEffect(() => {
    if (stateKbId !== undefined) {
      setKbId(stateKbId);
      return;
    }
    if (!sessionId) return;
    let cancelled = false;
    interviewApi
      .getSession(sessionId)
      .then(session => {
        if (!cancelled && session.knowledgeBaseId) {
          setKbId(session.knowledgeBaseId);
        }
      })
      .catch(() => {
        // Read failures to go through defaults without affecting the interview process
      });
    return () => {
      cancelled = true;
    };
  }, [sessionId, stateKbId]);

  useEffect(() => {
    if (!awaitingEvaluation || !sessionId || kbId === undefined) return;

    let cancelled = false;
    let timer: ReturnType<typeof setTimeout> | undefined;

    const pollEvaluation = async () => {
      try {
        const detail = await historyApi.getInterviewDetail(sessionId);
        if (cancelled) return;

        const completion = resolveKnowledgeBaseInterviewCompletion(
          detail.evaluateStatus,
          kbId,
          sessionId,
        );
        if (completion.kind === 'completed') {
          navigate(completion.path, { replace: true });
          return;
        }
        if (completion.kind === 'failed') {
          setEvaluationError(detail.evaluateError || 'The interview evaluation failed. Go to the interview log.');
          return;
        }
      } catch {
        if (!cancelled) {
          setEvaluationError('Assessment progress is not available for the time being and the system will continue to be tested');
        }
      }

      if (!cancelled) {
        timer = setTimeout(pollEvaluation, 3000);
      }
    };

    void pollEvaluation();
    return () => {
      cancelled = true;
      if (timer) clearTimeout(timer);
    };
  }, [awaitingEvaluation, kbId, navigate, sessionId]);

  if (!sessionId) {
    return <Navigate to="/knowledgebase-interview" replace />;
  }

  const backTarget = kbId
    ? `/knowledgebase-interview/${kbId}/questions`
    : '/knowledgebase-interview';

  const historyTarget = kbId
    ? `/knowledgebase-interview/${kbId}/interviews`
    : '/interviews';

  if (awaitingEvaluation) {
    return (
      <div className="max-w-xl mx-auto min-h-[55vh] flex items-center justify-center">
        <div className="w-full rounded-2xl border border-slate-100 dark:border-slate-700 bg-white dark:bg-slate-800 p-8 text-center shadow-sm">
          {evaluationError && !evaluationError.includes('Retry pending') ? (
            <AlertCircle className="w-12 h-12 mx-auto mb-4 text-red-500" />
          ) : (
            <Loader2 className="w-12 h-12 mx-auto mb-4 text-primary-500 animate-spin" />
          )}
          <h1 className="text-xl font-bold text-slate-900 dark:text-white">
            {evaluationError && !evaluationError.includes('Retry pending')
              ? 'Interview evaluation failed'
              : 'Generating interview evaluation'}
          </h1>
          <p className="mt-3 text-sm leading-6 text-slate-500 dark:text-slate-400">
            {evaluationError || 'The answer is saved in its entirety, usually in dozens of seconds. The results of this interview will be automatically opened when the evaluation is completed.'}
          </p>
          <div className="mt-6 flex justify-center gap-3">
            <button
              type="button"
              onClick={() => navigate(historyTarget)}
              className="px-4 py-2 rounded-lg border border-slate-200 dark:border-slate-700 text-sm text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-700"
            >
              Check interview records.
            </button>
            <button
              type="button"
              onClick={() => navigate(backTarget)}
              className="px-4 py-2 rounded-lg bg-primary-500 text-white text-sm font-medium hover:bg-primary-600"
            >
              Return to the archive
            </button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <Interview
      resumeText=""
      sessionIdToResume={sessionId}
      title="Knowledge-Base Interview"
      subtitle="Assess by topic rating rules from the enabled questionbox"
      loadingText="Loading knowledge base interview..."
      onBack={() => navigate(backTarget)}
      onInterviewComplete={() => setAwaitingEvaluation(true)}
    />
  );
}
