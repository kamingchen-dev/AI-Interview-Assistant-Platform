import { BrowserRouter, Navigate, Route, Routes, useLocation, useNavigate, useOutletContext, useParams } from 'react-router-dom';
import Layout from './components/Layout';
import { useEffect, useState, Suspense, lazy } from 'react';
import { historyApi, type InterviewDetail } from './api/history';
import type { Difficulty } from './components/UnifiedInterviewModal';
import type { CategoryDTO } from './api/skill';
import { Loader2 } from 'lucide-react';
import { ROUTE_PATTERNS, ROUTES } from './constants/routes';
import { createUuid } from './utils/uuid';

// Lazy load components
const UploadPage = lazy(() => import('./pages/UploadPage'));
const HistoryList = lazy(() => import('./pages/HistoryPage'));
const ResumeDetailPage = lazy(() => import('./pages/ResumeDetailPage'));
const Interview = lazy(() => import('./pages/InterviewPage'));
const InterviewHistoryPage = lazy(() => import('./pages/InterviewHistoryPage'));
const KnowledgeBaseQueryPage = lazy(() => import('./pages/KnowledgeBaseQueryPage'));
const KnowledgeBaseUploadPage = lazy(() => import('./pages/KnowledgeBaseUploadPage'));
const KnowledgeBaseManagePage = lazy(() => import('./pages/KnowledgeBaseManagePage'));
const KnowledgeBaseInterviewPage = lazy(() => import('./pages/KnowledgeBaseInterviewLandingPage'));
const KnowledgeBaseInterviewQuestionsPage = lazy(() => import('./pages/KnowledgeBaseInterviewQuestionsPage'));
const KnowledgeBaseInterviewSessionPage = lazy(() => import('./pages/KnowledgeBaseInterviewSessionPage'));
const VoiceInterviewPage = lazy(() => import('./pages/VoiceInterviewPage'));
const VoiceInterviewEvaluationPage = lazy(() => import('./pages/VoiceInterviewEvaluationPage'));
const InterviewSchedulePage = lazy(() => import('./pages/InterviewSchedulePage'));
const InterviewHubPage = lazy(() => import('./pages/InterviewHubPage'));
const SettingsPage = lazy(() => import('./pages/SettingsPage'));
const InterviewDetailPanel = lazy(() => import('./components/InterviewDetailPanel'));

// Loading component
const Loading = () => (
  <div className="flex items-center justify-center min-h-[50vh]">
    <div className="w-10 h-10 border-3 border-slate-200 border-t-primary-500 rounded-full animate-spin" />
  </div>
);

// Upload Page Packaging
function UploadPageWrapper() {
  const navigate = useNavigate();

  return <UploadPage onBack={() => navigate(ROUTES.resumeHistory)} />;
}

// History List Packer
function HistoryListWrapper() {
  const navigate = useNavigate();

  const handleSelectResume = (id: number) => {
    navigate(`/history/${id}`);
  };

  return <HistoryList onSelectResume={handleSelectResume} />;
}

// Resume page wrappers
function ResumeDetailWrapper() {
  const { resumeId } = useParams<{ resumeId: string }>();
  const navigate = useNavigate();
  const { openInterviewModalWithResume } = useOutletContext<{ openInterviewModalWithResume: (resumeId: number) => void }>();

  if (!resumeId) {
    return <Navigate to="/history" replace />;
  }

  const handleBack = () => {
    navigate('/history');
  };

  const handleStartInterview = (id: number) => {
    openInterviewModalWithResume(id);
  };

  return (
    <ResumeDetailPage
      resumeId={parseInt(resumeId, 10)}
      onBack={handleBack}
      onStartInterview={handleStartInterview}
    />
  );
}

interface InterviewEntryState {
  resumeId?: number;
  resumeText?: string;
  sessionIdToResume?: string;
  interviewConfig?: {
    skillId?: string;
    difficulty?: Difficulty;
    questionCount?: number;
    llmProvider?: string;
    customCategories?: CategoryDTO[];
    jdText?: string;
  };
}

// Simulation interview packaging
function InterviewWrapper() {
  const { resumeId, requestId, activeSessionId } = useParams<{
    resumeId: string;
    requestId: string;
    activeSessionId: string;
  }>();
  const navigate = useNavigate();
  const location = useLocation();
  const entryState = (location.state as InterviewEntryState | undefined) ?? {};
  const [resumeText, setResumeText] = useState<string>('');
  const [loading, setLoading] = useState(true);
  const effectiveResumeId = resumeId ? parseInt(resumeId, 10) : entryState.resumeId;

  useEffect(() => {
    // ResumeText from local status status priority
    const stateText = entryState.resumeText;
    if (stateText) {
      setResumeText(stateText);
      setLoading(false);
    } else if (effectiveResumeId) {
      // If not, get details of the resume from API
      historyApi.getResumeDetail(effectiveResumeId)
        .then(resume => {
          setResumeText(resume.resumeText);
          setLoading(false);
        })
        .catch(err => {
          console.error('Failed to access resume', err);
          setLoading(false);
        });
    } else {
      setLoading(false);
    }
  }, [effectiveResumeId, entryState.resumeText]);

  const handleBack = () => {
    if (effectiveResumeId) {
      navigate(`/history/${effectiveResumeId}`, { replace: false });
      return;
    }
    navigate('/history', { replace: false });
  };

  const handleInterviewComplete = () => {
    // Jump to interview log page after interview is completed
    navigate('/interviews');
  };

  const handleSessionCreated = (sessionId: string) => {
    navigate(ROUTES.interviewSession(sessionId), { replace: true, state: entryState });
  };

  if (!requestId && !activeSessionId && !entryState.sessionIdToResume) {
    return (
      <Navigate
        to={ROUTES.interviewCreate(createUuid())}
        replace
        state={{ ...entryState, resumeId: effectiveResumeId }}
      />
    );
  }

  if (loading) {
    return (
      <div className="flex items-center justify-center min-h-screen">
        <div className="text-center">
          <div className="w-10 h-10 border-3 border-slate-200 border-t-primary-500 rounded-full mx-auto mb-4 animate-spin" />
          <p className="text-slate-500">Loading...</p>
        </div>
      </div>
    );
  }

  return (
    <Interview
      resumeText={resumeText}
      resumeId={effectiveResumeId}
      sessionIdToResume={activeSessionId ?? entryState.sessionIdToResume}
      requestId={requestId}
      initialConfig={entryState.interviewConfig}
      onBack={handleBack}
      onSessionCreated={handleSessionCreated}
      onInterviewComplete={handleInterviewComplete}
    />
  );
}

function App() {
  return (
    <BrowserRouter>
      <Suspense fallback={<Loading />}>
        <Routes>
          <Route path="/" element={<Layout />}>
            {/* Default redirection to resume management page */}
            <Route index element={<Navigate to="/history" replace />} />

            {/* Upload Page */}
            <Route path="upload" element={<UploadPageWrapper />} />

            {/* List of historical records (CVB) */}
            <Route path="history" element={<HistoryListWrapper />} />

            {/* Resume Details */}
            <Route path="history/:resumeId" element={<ResumeDetailWrapper />} />

            {/* Interview Centre */}
            <Route path="interview-hub" element={<InterviewHubPage />} />

            {/* List of interview records */}
            <Route path="interviews" element={<InterviewHistoryWrapper />} />

            {/* Interview details */}
            <Route path="interviews/:sessionId" element={<InterviewDetailPageWrapper />} />

            {/* Simulation interview (general access) */}
            <Route path={ROUTES.interview.slice(1)} element={<InterviewWrapper />} />

            {/* Created text interview, request ID for refreshing piping etc. */}
            <Route path={ROUTE_PATTERNS.interviewCreate} element={<InterviewWrapper />} />

            {/* Ongoing text interview, resume session as ID when refreshed */}
            <Route path={ROUTE_PATTERNS.interviewSession} element={<InterviewWrapper />} />

            {/* Mock Interview */}
            <Route path="interview/:resumeId" element={<InterviewWrapper />} />

            {/* Voice Interview */}
            <Route path="voice-interview" element={<VoiceInterviewPageWrapper />} />

            {/* Speech interview assessment report */}
            <Route path="voice-interview/:sessionId/evaluation" element={<VoiceInterviewEvaluationPage />} />

            {/* Knowledge Base */}
            <Route path="knowledgebase" element={<KnowledgeBaseManagePageWrapper />} />

            {/* Knowledge-Base Interview */}
            <Route path="knowledgebase-interview" element={<KnowledgeBaseInterviewPage />} />
            <Route path="knowledgebase-interview/:knowledgeBaseId/questions" element={<KnowledgeBaseInterviewQuestionsPage />} />
            <Route path="knowledgebase-interview/:knowledgeBaseId/interviews" element={<KnowledgeBaseInterviewHistoryWrapper />} />
            <Route path="knowledgebase-interview/:knowledgeBaseId/interviews/:sessionId" element={<InterviewDetailPageWrapper />} />
            <Route path="knowledgebase-interview/:sessionId" element={<KnowledgeBaseInterviewSessionPage />} />

            {/* Knowledge base uploads */}
            <Route path="knowledgebase/upload" element={<KnowledgeBaseUploadPageWrapper />} />

            {/* Interview schedule management */}
            <Route path="interview-schedule" element={<InterviewSchedulePage />} />

            {/* Settings */}
            <Route path="settings" element={<SettingsPage />} />

            {/* Questions and Answers Assistant (knowledge base chat) */}
            <Route path="knowledgebase/chat" element={<KnowledgeBaseQueryPageWrapper />} />
          </Route>

        </Routes>
      </Suspense>
    </BrowserRouter>
  );
}

// Interview record page packaging
function InterviewHistoryWrapper() {
  const navigate = useNavigate();
  const { openInterviewModalWithResume } = useOutletContext<{ openInterviewModalWithResume: (resumeId: number) => void }>();

  const handleBack = () => {
    navigate('/history');
  };

  const handleViewInterview = async (sessionId: string, _resumeId?: number) => {
    navigate(`/interviews/${sessionId}`);
  };

  const handleRestartInterview = (resumeId: number) => {
    openInterviewModalWithResume(resumeId);
  };

  const handleContinueInterview = (sessionId: string) => {
    navigate(ROUTES.interviewSession(sessionId));
  };

  return <InterviewHistoryPage onBack={handleBack} onViewInterview={handleViewInterview} onRestartInterview={handleRestartInterview} onContinueInterview={handleContinueInterview} />;
}

// Knowledge bank interview record page packaging
function KnowledgeBaseInterviewHistoryWrapper() {
  const navigate = useNavigate();
  const { knowledgeBaseId } = useParams<{ knowledgeBaseId: string }>();
  const id = knowledgeBaseId ? Number(knowledgeBaseId) : NaN;

  if (Number.isNaN(id)) {
    return <Navigate to="/knowledgebase-interview" replace />;
  }

  const handleBack = () => {
    navigate(`/knowledgebase-interview/${id}/questions`);
  };

  const handleViewInterview = (sessionId: string) => {
    navigate(`/knowledgebase-interview/${id}/interviews/${sessionId}`);
  };

  const handleContinueInterview = (sessionId: string) => {
    navigate(`/knowledgebase-interview/${sessionId}`, { state: { knowledgeBaseId: id } });
  };

  return (
    <InterviewHistoryPage
      knowledgeBaseId={id}
      onBack={handleBack}
      onViewInterview={handleViewInterview}
      onContinueInterview={handleContinueInterview}
    />
  );
}

// Interview Details Report Page Packer
function InterviewDetailPageWrapper() {
  const { sessionId } = useParams<{ sessionId: string }>();
  const { knowledgeBaseId } = useParams<{ knowledgeBaseId?: string }>();
  const navigate = useNavigate();
  const [interview, setInterview] = useState<InterviewDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const backTarget = knowledgeBaseId
    ? `/knowledgebase-interview/${knowledgeBaseId}/interviews`
    : '/interviews';

  useEffect(() => {
    if (!sessionId) {
      navigate(backTarget);
      return;
    }
    historyApi.getInterviewDetail(sessionId)
      .then(detail => {
        setInterview(detail);
        setLoading(false);
      })
      .catch(() => {
        setError('Failed to load interview details');
        setLoading(false);
      });
  }, [sessionId, navigate, backTarget]);

  if (loading) {
    return (
      <div className="flex items-center justify-center min-h-[50vh]">
        <Loader2 className="w-8 h-8 text-primary-500 animate-spin" />
      </div>
    );
  }

  if (error || !interview) {
    return (
      <div className="flex items-center justify-center min-h-[50vh]">
        <div className="text-center">
          <p className="text-red-500 mb-4">{error || 'The interview record doesn\'t exist.'}</p>
          <button
            onClick={() => navigate(backTarget)}
            className="px-5 py-2 bg-primary-500 text-white rounded-lg hover:bg-primary-600"
          >
            Return to interview log
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="max-w-4xl mx-auto">
      <div className="flex items-center gap-3 mb-6">
        <button
          onClick={() => navigate(backTarget)}
          className="p-2 text-slate-400 hover:text-slate-600 hover:bg-slate-100 rounded-lg transition-colors"
        >
          <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
            <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M15 19l-7-7 7-7" />
          </svg>
        </button>
        <h1 className="text-xl font-bold text-slate-900 dark:text-white">
          Interview details#{sessionId!.slice(-8)}
        </h1>
      </div>
      <InterviewDetailPanel interview={interview} />
    </div>
  );
}
function KnowledgeBaseManagePageWrapper() {
  const navigate = useNavigate();

  const handleUpload = () => {
    navigate(ROUTES.knowledgebaseUpload);
  };

  const handleChat = () => {
    navigate('/knowledgebase/chat');
  };

  return <KnowledgeBaseManagePage onUpload={handleUpload} onChat={handleChat} />;
}

// Question and answer packaging for the knowledge base
function KnowledgeBaseQueryPageWrapper() {
  const navigate = useNavigate();
  const location = useLocation();
  const isChatMode = location.pathname === '/knowledgebase/chat';

  const handleBack = () => {
    if (isChatMode) {
      navigate('/knowledgebase');
    } else {
      navigate('/history');
    }
  };

  const handleUpload = () => {
    navigate(ROUTES.knowledgebaseUpload);
  };

  return <KnowledgeBaseQueryPage onBack={handleBack} onUpload={handleUpload} />;
}

// Page Packer Uploading in Knowledge Base
function KnowledgeBaseUploadPageWrapper() {
  const navigate = useNavigate();

  const handleBack = () => {
    navigate('/knowledgebase');
  };

  return <KnowledgeBaseUploadPage onBack={handleBack} />;
}

// Voice interview page wrapper
function VoiceInterviewPageWrapper() {
  return <VoiceInterviewPage />;
}

export default App;
