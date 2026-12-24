import {useCallback, useEffect, useState} from 'react';
import {useNavigate} from 'react-router-dom';
import {AnimatePresence, motion} from 'framer-motion';
import {AlertCircle, CheckCircle, Clock, FileStack, RefreshCw, Sparkles, Upload} from 'lucide-react';
import {historyApi, ResumeListItem} from '../api/history';
import DeleteConfirmDialog from '../components/DeleteConfirmDialog';
import {formatDateOnly} from '../utils/date';
import {getScoreProgressColor} from '../utils/score';
import { ROUTES } from '../constants/routes';
import PageHeading from '../components/PageHeading';

interface HistoryListProps {
  onSelectResume: (id: number) => void;
}

function isAnalyzing(status?: string): boolean {
  return status === 'PENDING' || status === 'PROCESSING';
}

function AnalyzeStatusIcon({status}: { status?: string }) {
  if (status === 'FAILED') return <AlertCircle className="w-4 h-4 text-red-500 dark:text-red-400"/>;
  if (isAnalyzing(status)) return <RefreshCw className="w-4 h-4 text-blue-500 dark:text-blue-400 animate-spin"/>;
  if (status === 'COMPLETED') return <CheckCircle className="w-4 h-4 text-green-500 dark:text-green-400"/>;
  return <Clock className="w-4 h-4 text-yellow-500 dark:text-yellow-400"/>;
}

function getAnalyzeStatusText(status?: string): string {
  if (status === 'FAILED') return 'Analysis Failed';
  if (status === 'PROCESSING') return 'Analyzing';
  if (status === 'PENDING') return 'Analysis Queued';
  if (status === 'COMPLETED') return 'Analysis Complete';
  return 'Not analyzed';
}

function resumesEqual(a: ResumeListItem[], b: ResumeListItem[]): boolean {
  if (a.length !== b.length) return false;
  for (let i = 0; i < a.length; i++) {
    if (a[i].id !== b[i].id ||
        a[i].analyzeStatus !== b[i].analyzeStatus ||
        a[i].latestScore !== b[i].latestScore ||
        a[i].interviewCount !== b[i].interviewCount) return false;
  }
  return true;
}

export default function HistoryList({onSelectResume}: HistoryListProps) {
  const navigate = useNavigate();
  const [resumes, setResumes] = useState<ResumeListItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(false);
  const [searchTerm, setSearchTerm] = useState('');
  const [deletingId, setDeletingId] = useState<number | null>(null);
  const [deleteConfirm, setDeleteConfirm] = useState<{ id: number; filename: string } | null>(null);

  const loadResumes = useCallback((isPolling = false, signal?: AbortSignal) => historyApi.getResumes()
    .then(data => {
      if (signal?.aborted) return;
      if (!Array.isArray(data)) throw new Error('Invalid resume list');
      if (!isPolling) setLoadError(false);
      setResumes(prev => {
        if (isPolling && resumesEqual(prev, data)) return prev;
        return data;
      });
    }).catch(err => {
      if (signal?.aborted) return;
      console.error('Failed to load history', err);
      if (!isPolling) setLoadError(true);
    }).finally(() => {
      if (!signal?.aborted && !isPolling) setLoading(false);
    }), []);

  useEffect(() => {
    const request = new AbortController();
    void loadResumes(false, request.signal);
    return () => request.abort();
  }, [loadResumes]);

  // Rounding: start 3s when profile is analysed
  const hasAnalyzing = resumes.some(r => isAnalyzing(r.analyzeStatus));

  useEffect(() => {
    if (!hasAnalyzing) return;
    const id = window.setInterval(() => loadResumes(true), 3000);
    return () => clearInterval(id);
  }, [hasAnalyzing, loadResumes]);

  const handleDeleteClick = (id: number, filename: string, e: React.MouseEvent) => {
    e.stopPropagation();
    setDeleteConfirm({id, filename});
  };

  const handleDeleteConfirm = async () => {
    if (!deleteConfirm) return;

    const {id} = deleteConfirm;
    setDeletingId(id);
    try {
      await historyApi.deleteResume(id);
      await loadResumes();
      setDeleteConfirm(null);
    } catch (err) {
      alert(err instanceof Error ? err.message : 'Delete failed. Please try again later');
    } finally {
      setDeletingId(null);
    }
  };

  const filteredResumes = resumes.filter(resume =>
    resume.filename.toLowerCase().includes(searchTerm.toLowerCase())
  );

  return (
    <motion.div
      className="@container mx-auto min-w-0 max-w-7xl"
      initial={{opacity: 0}}
      animate={{opacity: 1}}
    >
      <PageHeading
        title="Resume Review"
        description="Upload resumes and review feedback on your experience and skills."
        icon={<FileStack className="size-6" />}
        actions={
          <>
            <button
              type="button"
              onClick={() => navigate(ROUTES.resumeUpload)}
              className="inline-flex min-h-10 items-center gap-2 rounded-xl bg-primary-600 px-4 text-sm font-medium text-white transition-colors hover:bg-primary-700"
            >
              <Upload className="size-4" aria-hidden="true" />
              Upload Resume
            </button>
            <button
              type="button"
              onClick={() => navigate('/interview-hub')}
              className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-slate-200 bg-white px-4 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50 dark:border-slate-600 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              <Sparkles className="size-4" aria-hidden="true" />
              Mock Interview
            </button>
          </>
        }
      />

      {/* Search Bar */}
      <div className="mb-6">
        <div className="flex items-center gap-3 bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-600 rounded-xl px-4 py-3 max-w-md focus-within:border-primary-500 focus-within:ring-2 focus-within:ring-primary-100 transition-all">
          <svg className="w-5 h-5 text-slate-400" viewBox="0 0 24 24" fill="none">
            <circle cx="11" cy="11" r="8" stroke="currentColor" strokeWidth="2"/>
            <line x1="21" y1="21" x2="16.65" y2="16.65" stroke="currentColor" strokeWidth="2" strokeLinecap="round"/>
          </svg>
          <input
            type="search"
            aria-label="Search resumes"
            placeholder="Search resumes..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="min-w-0 flex-1 outline-none text-slate-700 dark:text-slate-200 placeholder:text-slate-400 bg-transparent"
          />
        </div>
      </div>

      {/* Loading State */}
      {loading && (
        <div className="text-center py-12" role="status">
          <motion.div
            className="w-10 h-10 border-3 border-slate-200 dark:text-slate-200 border-t-primary-500 rounded-full mx-auto mb-4"
            animate={{rotate: 360}}
            transition={{duration: 1, repeat: Infinity, ease: "linear"}}
          />
          <p className="text-sm text-slate-500 dark:text-slate-400">Loading resumes…</p>
        </div>
      )}

      {!loading && loadError && (
        <div role="alert" className="rounded-2xl border border-slate-200 bg-white p-8 text-center dark:border-slate-700 dark:bg-slate-800">
          <p className="font-semibold text-slate-800 dark:text-white">Could not load resumes</p>
          <button type="button" onClick={() => {
            setLoading(true);
            setLoadError(false);
            void loadResumes();
          }} className="mt-3 text-sm font-medium text-primary-700 hover:underline dark:text-primary-300">
            Try again
          </button>
        </div>
      )}

      {/* Empty */}
      {!loading && !loadError && filteredResumes.length === 0 && (
        <motion.div
          className="rounded-2xl border border-slate-200 bg-white px-4 py-12 text-center dark:border-slate-700 dark:bg-slate-800"
          initial={{opacity: 0, scale: 0.95}}
          animate={{opacity: 1, scale: 1}}
        >
          <FileStack className="mx-auto mb-3 size-6 text-slate-400" aria-hidden="true" />
          <h2 className="font-semibold text-slate-800 dark:text-white">
            {resumes.length ? 'No matching resumes' : 'No resumes yet'}
          </h2>
          <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
            {resumes.length ? 'Try a different file name.' : 'Upload a resume to get your first analysis.'}
          </p>
        </motion.div>
      )}

      {/* Table */}
      {!loading && !loadError && filteredResumes.length > 0 && (
        <motion.div
          className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm dark:border-slate-700 dark:bg-slate-800"
          initial={{opacity: 0, y: 20}}
          animate={{opacity: 1, y: 0}}
          transition={{delay: 0.2}}
        >
          <table className="w-full">
            <thead>
            <tr className="bg-slate-50 dark:bg-slate-700/50 border-b border-slate-100 dark:border-slate-600">
              <th scope="col" className="px-3 py-3 text-left text-xs font-semibold text-slate-600 sm:px-4 dark:text-slate-300">Resume</th>
              <th scope="col" className="hidden px-4 py-3 text-left text-xs font-semibold text-slate-600 @min-[52rem]:table-cell dark:text-slate-300">Upload date</th>
              <th scope="col" className="hidden px-4 py-3 text-left text-xs font-semibold text-slate-600 @min-[52rem]:table-cell dark:text-slate-300">Analysis</th>
              <th scope="col" className="hidden px-4 py-3 text-left text-xs font-semibold text-slate-600 @min-[52rem]:table-cell dark:text-slate-300">AI score</th>
              <th scope="col" className="px-2 py-3 text-left text-xs font-semibold text-slate-600 sm:px-4 dark:text-slate-300">Mock interviews</th>
              <th scope="col" className="w-12 @min-[52rem]:w-20"><span className="sr-only">Actions</span></th>
            </tr>
            </thead>
            <tbody>
            <AnimatePresence>
              {filteredResumes.map((resume, index) => (
                <motion.tr
                  key={resume.id}
                  initial={{opacity: 0, x: -20}}
                  animate={{opacity: 1, x: 0}}
                  transition={{delay: index * 0.05}}
                  onClick={() => onSelectResume(resume.id)}
                  className="border-b border-slate-100 dark:border-slate-700 last:border-0 hover:bg-slate-50 dark:hover:bg-slate-700 cursor-pointer transition-colors group"
                >
                  <td className="px-3 py-3 sm:px-4 @min-[52rem]:py-4">
                    <div className="flex min-w-0 items-center gap-3">
                      <div
                        className="hidden size-10 shrink-0 items-center justify-center rounded-xl bg-primary-50 text-primary-600 sm:flex dark:bg-primary-900/30 dark:text-primary-400">
                        <svg className="w-5 h-5" viewBox="0 0 24 24" fill="none">
                          <path d="M14 2H6C5.46957 2 4.96086 2.21071 4.58579 2.58579C4.21071 2.96086 4 3.46957 4 4V20C4 20.5304 4.21071 21.0391 4.58579 21.4142C4.96086 21.7893 5.46957 22 6 22H18C18.5304 22 19.0391 21.7893 19.4142 21.4142C19.7893 21.0391 20 20.5304 20 20V8L14 2Z"
                                stroke="currentColor" strokeWidth="2" strokeLinecap="round"
                                strokeLinejoin="round"/>
                          <polyline points="14,2 14,8 20,8" stroke="currentColor" strokeWidth="2"
                                    strokeLinecap="round" strokeLinejoin="round"/>
                        </svg>
                      </div>
                      <div className="min-w-0">
                        <button
                          type="button"
                          onClick={(event) => {
                            event.stopPropagation();
                            onSelectResume(resume.id);
                          }}
                          className="text-left text-sm font-medium text-slate-800 [overflow-wrap:anywhere] hover:text-primary-700 focus-visible:underline dark:text-white dark:hover:text-primary-300"
                        >
                          {resume.filename}
                        </button>
                        <div className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-slate-500 @min-[52rem]:hidden dark:text-slate-400">
                          <span>{formatDateOnly(resume.uploadedAt)}</span>
                          <span className="inline-flex items-center gap-1">
                            <AnalyzeStatusIcon status={resume.analyzeStatus}/>
                            {getAnalyzeStatusText(resume.analyzeStatus)}
                          </span>
                          {resume.analyzeStatus === 'COMPLETED' && typeof resume.latestScore === 'number' && (
                            <span>{resume.latestScore}/100</span>
                          )}
                        </div>
                      </div>
                    </div>
                  </td>
                  <td className="hidden px-4 py-4 text-sm text-slate-500 @min-[52rem]:table-cell dark:text-slate-400">{formatDateOnly(resume.uploadedAt)}</td>
                  <td className="hidden px-4 py-4 @min-[52rem]:table-cell">
                    <div className="flex items-center gap-2">
                      <AnalyzeStatusIcon status={resume.analyzeStatus}/>
                      <span className="text-sm text-slate-600 dark:text-slate-300">
                        {getAnalyzeStatusText(resume.analyzeStatus)}
                      </span>
                    </div>
                  </td>
                  <td className="hidden px-4 py-4 @min-[52rem]:table-cell">
                    {resume.analyzeStatus === 'COMPLETED' && typeof resume.latestScore === 'number' ? (
                      <div className="flex items-center gap-3">
                        <div
                          className="w-20 h-2 bg-slate-100 dark:bg-slate-700 rounded-full overflow-hidden">
                          <motion.div
                            className={`h-full ${getScoreProgressColor(resume.latestScore)} rounded-full`}
                            initial={{width: 0}}
                            animate={{width: `${resume.latestScore}%`}}
                            transition={{duration: 0.8, delay: index * 0.05}}
                          />
                        </div>
                        <span className="font-bold text-slate-800 dark:text-white">{resume.latestScore}</span>
                      </div>
                    ) : isAnalyzing(resume.analyzeStatus) ? (
                      <span className="text-blue-500 dark:text-blue-400 text-sm">Generating...</span>
                    ) : resume.analyzeStatus === 'FAILED' ? (
                      <span className="text-red-500 dark:text-red-400 text-sm"
                            title={resume.analyzeError}>Failed</span>
                    ) : (
                      <span className="text-slate-400 dark:text-slate-500">-</span>
                    )}
                  </td>
                  <td className="px-2 py-3 sm:px-4 @min-[52rem]:py-4">
                    {resume.interviewCount > 0 ? (
                      <span
                        className="inline-block whitespace-nowrap rounded-full bg-primary-50 px-2.5 py-1 text-xs font-medium text-primary-700 dark:bg-primary-900/30 dark:text-primary-300">
                        {resume.interviewCount} {resume.interviewCount === 1 ? 'interview' : 'interviews'}
                      </span>
                    ) : (
                      <span
                        className="inline-block whitespace-nowrap rounded-full bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-600 dark:bg-slate-700 dark:text-slate-300">Not started</span>
                    )}
                  </td>
                  <td className="pr-2 @min-[52rem]:pr-4">
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={(e) => handleDeleteClick(resume.id, resume.filename, e)}
                        disabled={deletingId === resume.id}
                        className="p-2 text-slate-400 hover:text-red-500 hover:bg-red-50 dark:hover:bg-red-900/30 rounded-lg transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
                        title="Delete resume"
                      >
                        {deletingId === resume.id ? (
                          <motion.div
                            className="w-5 h-5 border-2 border-red-500 border-t-transparent rounded-full"
                            animate={{rotate: 360}}
                            transition={{duration: 1, repeat: Infinity, ease: "linear"}}
                          />
                        ) : (
                          <svg className="w-5 h-5" viewBox="0 0 24 24" fill="none">
                            <path d="M3 6H5H21M8 6V4C8 3.46957 8.21071 2.96086 8.58579 2.58579C8.96086 2.21071 9.46957 2 10 2H14C14.5304 2 15.0391 2.21071 15.4142 2.58579C15.7893 2.96086 16 3.46957 16 4V6M19 6V20C19 20.5304 18.7893 21.0391 18.4142 21.4142C18.0391 21.7893 17.5304 22 17 22H7C6.46957 22 5.96086 21.7893 5.58579 21.4142C5.21071 21.0391 5 20.5304 5 20V6H19Z"
                                  stroke="currentColor" strokeWidth="2" strokeLinecap="round"
                                  strokeLinejoin="round"/>
                            <path d="M10 11V17M14 11V17" stroke="currentColor" strokeWidth="2"
                                  strokeLinecap="round" strokeLinejoin="round"/>
                          </svg>
                        )}
                      </button>
                      <svg
                        className="hidden size-5 text-slate-300 transition-all group-hover:translate-x-1 group-hover:text-primary-500 @min-[52rem]:block dark:text-slate-600"
                        viewBox="0 0 24 24" fill="none">
                        <polyline points="9,18 15,12 9,6" stroke="currentColor" strokeWidth="2"
                                  strokeLinecap="round" strokeLinejoin="round"/>
                      </svg>
                    </div>
                  </td>
                </motion.tr>
              ))}
            </AnimatePresence>
            </tbody>
          </table>
        </motion.div>
      )}

      {/* Delete confirmation dialogue */}
      <DeleteConfirmDialog
        open={deleteConfirm !== null}
        item={deleteConfirm}
        itemType="Resume"
        loading={deletingId !== null}
        onConfirm={handleDeleteConfirm}
        onCancel={() => setDeleteConfirm(null)}
        customMessage={
          deleteConfirm ? (
            <>
              <p className="mb-2">Delete <strong>{deleteConfirm.filename}</strong> and its related records?</p>
              <p className="text-sm text-slate-500 dark:text-slate-400 mb-2">Deleted at the same time:</p>
              <ul className="text-sm text-slate-500 dark:text-red-400 list-disc list-inside mb-2">
                <li>Resume analysis reports</li>
                <li>All mock interview records</li>
              </ul>
              <p className="text-sm font-semibold text-red-600">This operation cannot be restored!</p>
            </>
          ) : undefined
        }
      />
    </motion.div>
  );
}
