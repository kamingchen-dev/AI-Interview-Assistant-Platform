import {useMemo} from 'react';
import {motion} from 'framer-motion';
import RadarChart from './RadarChart';
import ScoreProgressBar from './ScoreProgressBar';
import {formatDateTime} from '../utils/date';
import {AlertCircle, CheckCircle2, Clock, Download, Loader2, RefreshCw, Target, TrendingUp,} from 'lucide-react';
import type {AnalyzeStatus} from '../api/history';

interface AnalysisPanelProps {
  analysis: any;
  analyzeStatus?: AnalyzeStatus;
  analyzeError?: string;
  onExport: () => void;
  exporting: boolean;
  onReanalyze?: () => void;
  reanalyzing?: boolean;
}

/**
 * Panorama module for curriculum analysis
 */
export default function AnalysisPanel({
  analysis,
  analyzeStatus,
  analyzeError,
  onExport,
  exporting,
  onReanalyze,
  reanalyzing,
}: AnalysisPanelProps) {
  // Prepare radar data.
  const radarData = useMemo(() => {
    if (!analysis) return [];

    const projectScore = analysis.projectScore || 0;
    const skillMatchScore = analysis.skillMatchScore || 0;
    const contentScore = analysis.contentScore || 0;
    const structureScore = analysis.structureScore || 0;
    const expressionScore = analysis.expressionScore || 0;

    const projectFullMark = 40;
    const skillMatchFullMark = 20;
    const contentFullMark = 15;
    const structureFullMark = 15;
    const expressionFullMark = 10;

    return [
      {
        subject: 'Expression of professionalism',
        score: expressionScore,
        fullMark: expressionFullMark
      },
      {
        subject: 'Skills Match',
        score: skillMatchScore,
        fullMark: skillMatchFullMark
      },
      {
        subject: 'Content',
        score: contentScore,
        fullMark: contentFullMark
      },
      {
        subject: 'Structure',
        score: structureScore,
        fullMark: structureFullMark
      },
      {
        subject: 'Project experience',
        score: projectScore,
        fullMark: projectFullMark
      }
    ];
  }, [analysis]);

  // Recommendations classified by priority
  const suggestionsByPriority = useMemo(() => {
    if (!analysis?.suggestions) return { high: [], medium: [], low: [] };

    const suggestions = analysis.suggestions;
    return {
      high: suggestions.filter((s: any) => s.priority === 'High'),
      medium: suggestions.filter((s: any) => s.priority === 'Medium'),
      low: suggestions.filter((s: any) => s.priority === 'Low')
    };
  }, [analysis]);

  const getPriorityColor = (priority: string) => {
    switch (priority) {
      case 'High':
        return 'bg-red-50 dark:bg-red-900/20 border-red-200 dark:border-red-800 text-red-700 dark:text-red-400';
      case 'Medium':
        return 'bg-amber-50 dark:bg-amber-900/20 border-amber-200 dark:border-amber-800 text-amber-700 dark:text-amber-400';
      case 'Low':
        return 'bg-blue-50 dark:bg-blue-900/20 border-blue-200 dark:border-blue-800 text-blue-700 dark:text-blue-400';
      default:
        return 'bg-slate-50 dark:bg-slate-800 border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300';
    }
  };

  const getPriorityBadgeColor = (priority: string) => {
    switch (priority) {
      case 'High':
        return 'bg-red-500 text-white';
      case 'Medium':
        return 'bg-amber-500 text-white';
      case 'Low':
        return 'bg-blue-500 text-white';
      default:
        return 'bg-slate-500 text-white';
    }
  };

  const getCategoryColor = (category: string) => {
    const colors: Record<string, string> = {
      'Projects': 'bg-purple-100 dark:bg-purple-900/50 text-purple-700 dark:text-purple-300',
      'Skills': 'bg-indigo-100 dark:bg-indigo-900/50 text-indigo-700 dark:text-indigo-300',
      'Content': 'bg-emerald-100 dark:bg-emerald-900/50 text-emerald-700 dark:text-emerald-300',
      'Format': 'bg-pink-100 dark:bg-pink-900/50 text-pink-700 dark:text-pink-300',
      'Structure': 'bg-cyan-100 dark:bg-cyan-900/50 text-cyan-700 dark:text-cyan-300',
      'Writing': 'bg-orange-100 dark:bg-orange-900/50 text-orange-700 dark:text-orange-300'
    };
    return colors[category] || 'bg-slate-100 dark:bg-slate-700 text-slate-700 dark:text-slate-300';
  };

  // Test the validity of the analysis
  const hasErrorKeywords = analysis?.summary && (
    analysis.summary.includes('I/O error') ||
    analysis.summary.includes('An error occurred during analysis') ||
    analysis.summary.includes('Resume analysis failed') ||
    analysis.summary.includes('Remote host terminated') ||
    analysis.summary.includes('handshake')
  );
  const isAnalysisValid = analysis &&
    analysis.overallScore >= 10 &&
    analysis.summary &&
    !hasErrorKeywords;

  // To determine whether it's "analysed" or not.
  const isProcessing = analyzeStatus === 'PENDING' ||
    analyzeStatus === 'PROCESSING' ||
    (analyzeStatus === undefined && !analysis);

  // Processing state in analysis
  if (isProcessing) {
    const isExplicitProcessing = analyzeStatus === 'PROCESSING';
    return (
        <div className="bg-white dark:bg-slate-800 rounded-2xl p-12 text-center">
          <div
              className="w-16 h-16 mx-auto mb-6 bg-blue-100 dark:bg-blue-900/50 rounded-full flex items-center justify-center">
          {isExplicitProcessing ? (
              <Loader2 className="w-8 h-8 text-blue-500 dark:text-blue-400 animate-spin"/>
          ) : (
              <Clock className="w-8 h-8 text-yellow-500 dark:text-yellow-400"/>
          )}
        </div>
          <h3 className="text-xl font-semibold text-slate-700 dark:text-slate-300 mb-2">
          {isExplicitProcessing ? 'AI is analyzing...' : 'Analysis Queued'}
        </h3>
          <p className="text-slate-500 dark:text-slate-400 mb-4">
          {isExplicitProcessing
            ? 'Please wait. AI is in the process of analysing your resume in depth.'
            : 'Resumed successfully uploaded, beginning analysis of AI'}
        </p>
          <p className="text-sm text-slate-400 dark:text-slate-500">Page will automatically refresh the analysis</p>
      </div>
    );
  }

  // Process analysis failed
  if (analyzeStatus === 'FAILED' || !isAnalysisValid) {
    return (
        <div className="bg-white dark:bg-slate-800 rounded-2xl p-12 text-center">
          <div
              className="w-16 h-16 mx-auto mb-6 bg-red-100 dark:bg-red-900/50 rounded-full flex items-center justify-center">
            <AlertCircle className="w-8 h-8 text-red-500 dark:text-red-400"/>
        </div>
          <h3 className="text-xl font-semibold text-slate-700 dark:text-slate-300 mb-2">Analysis Failed</h3>
          <p className="text-slate-500 dark:text-slate-400 mb-4">AI service is not available for the time being. Please try again later.</p>
        {(analyzeError || analysis?.summary) && (
            <div
                className="mt-4 p-4 bg-red-50 dark:bg-red-900/30 border border-red-200 dark:border-red-800 rounded-lg text-left mb-4">
              <p className="text-sm text-red-600 dark:text-red-400">{analyzeError || analysis.summary}</p>
          </div>
        )}
        {onReanalyze && (
          <motion.button
            onClick={onReanalyze}
            disabled={reanalyzing}
            className="px-6 py-2.5 bg-primary-500 text-white rounded-xl font-medium hover:bg-primary-600 transition-colors disabled:opacity-50 flex items-center gap-2 mx-auto"
            whileHover={{ scale: 1.02 }}
            whileTap={{ scale: 0.98 }}
          >
            <RefreshCw className={`w-4 h-4 ${reanalyzing ? 'animate-spin' : ''}`} />
            {reanalyzing ? 'Reanalyzing...' : 'Reanalyze'}
          </motion.button>
        )}
      </div>
    );
  }

  const projectScore = analysis.projectScore || 0;
  const skillMatchScore = analysis.skillMatchScore || 0;
  const contentScore = analysis.contentScore || 0;
  const structureScore = analysis.structureScore || 0;
  const expressionScore = analysis.expressionScore || 0;

  return (
    <div className="space-y-6">
      {/* Core evaluation and radar maps */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Core evaluations */}
        <motion.div
            className="bg-white dark:bg-slate-800 rounded-2xl p-6"
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.1 }}
        >
          <div className="flex items-center justify-between mb-6">
            <div className="flex items-center gap-2 text-slate-500 dark:text-slate-400">
              <TrendingUp className="w-5 h-5" />
              <span className="font-semibold">Core evaluations</span>
            </div>
            <div className="flex items-center gap-2">
              {onReanalyze && (
                <motion.button
                  onClick={onReanalyze}
                  disabled={reanalyzing}
                  className="px-4 py-2 border border-slate-200 dark:border-slate-600 bg-white dark:bg-slate-700 rounded-lg text-slate-600 dark:text-slate-300 text-sm font-medium hover:bg-slate-50 dark:hover:bg-slate-600 transition-all disabled:opacity-50 flex items-center gap-2"
                  whileHover={{ scale: 1.02 }}
                  whileTap={{ scale: 0.98 }}
                >
                  <RefreshCw className={`w-4 h-4 ${reanalyzing ? 'animate-spin' : ''}`} />
                  {reanalyzing ? 'Reanalyzing...' : 'Reanalyze'}
                </motion.button>
              )}
              <motion.button
                onClick={onExport}
                disabled={exporting}
                className="px-4 py-2 border border-slate-200 dark:border-slate-600 bg-white dark:bg-slate-700 rounded-lg text-slate-600 dark:text-slate-300 text-sm font-medium hover:bg-slate-50 dark:hover:bg-slate-600 transition-all disabled:opacity-50 flex items-center gap-2"
                whileHover={{ scale: 1.02 }}
                whileTap={{ scale: 0.98 }}
              >
                <Download className="w-4 h-4" />
                {exporting ? 'Exporting...' : 'Export Analysis Report'}
              </motion.button>
            </div>
          </div>

          <div
              className="bg-gradient-to-br from-emerald-50 dark:from-emerald-900/30 to-green-50 dark:to-slate-800 rounded-xl p-6">
            <p className="text-lg text-slate-800 dark:text-white leading-relaxed mb-6">
              {analysis.summary || 'Candidates have a solid technical base and experience with large project structures.'}
            </p>

            <div className="grid grid-cols-2 gap-4 mb-4">
              <div className="bg-white dark:bg-slate-800 rounded-xl p-5">
                <span className="text-sm font-semibold text-emerald-600 dark:text-emerald-400 block mb-2">Total</span>
                <span className="text-4xl font-bold text-slate-900 dark:text-white">{analysis.overallScore || 0}</span>
                <span className="text-sm text-slate-500 dark:text-slate-400">/ 100</span>
              </div>
              <div className="bg-white dark:bg-slate-800 rounded-xl p-5">
                <span
                    className="text-sm font-semibold text-emerald-600 dark:text-emerald-400 block mb-2">Analysis time</span>
                <span className="text-sm text-slate-700 dark:text-slate-300">
                  {formatDateTime(analysis.analyzedAt)}
                </span>
              </div>
            </div>

            {/* Advantage label */}
            {analysis.strengths && analysis.strengths.length > 0 && (
                <div className="bg-white dark:bg-slate-800 rounded-xl p-4">
                  <span
                      className="text-sm font-semibold text-emerald-600 dark:text-emerald-400 block mb-3">Bright spot of advantage</span>
                <div className="flex flex-wrap gap-2">
                  {analysis.strengths.map((s: string, i: number) => (
                      <span key={i}
                            className="px-3 py-1.5 bg-emerald-100 dark:bg-emerald-900/50 text-emerald-700 dark:text-emerald-300 border border-emerald-200 dark:border-emerald-800 rounded-lg text-sm font-medium">
                      {s}
                    </span>
                  ))}
                </div>
              </div>
            )}
          </div>
        </motion.div>

        {/* Multidimensional Rating Radar Chart */}
        <motion.div
            className="bg-white dark:bg-slate-800 rounded-2xl p-6"
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.2 }}
        >
          <div className="flex items-center gap-2 text-slate-500 dark:text-slate-400 mb-6">
            <Target className="w-5 h-5" />
            <span className="font-semibold">Multidimensional Rating</span>
          </div>

          <RadarChart data={radarData} height={320} />

          {/* Quantum Details */}
          <div className="mt-4 grid grid-cols-2 gap-3">
            <ScoreProgressBar
              label="Project experience"
              score={projectScore}
              maxScore={40}
              color="bg-purple-500"
              delay={0.3}
              className="col-span-2"
            />
            <ScoreProgressBar
              label="Skills Match"
              score={skillMatchScore}
              maxScore={20}
              color="bg-blue-500"
              delay={0.4}
            />
            <ScoreProgressBar
              label="Content"
              score={contentScore}
              maxScore={15}
              color="bg-emerald-500"
              delay={0.5}
            />
            <ScoreProgressBar
              label="Structure"
              score={structureScore}
              maxScore={15}
              color="bg-cyan-500"
              delay={0.6}
            />
            <ScoreProgressBar
              label="Expression of professionalism"
              score={expressionScore}
              maxScore={10}
              color="bg-orange-500"
              delay={0.7}
            />
          </div>
        </motion.div>
      </div>

      {/* Recommendations for improvement - classified by priority */}
      <motion.div
          className="bg-white dark:bg-slate-800 rounded-2xl p-6"
        initial={{ opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ delay: 0.3 }}
      >
        <div className="flex items-center gap-2 text-slate-500 dark:text-slate-400 mb-6">
          <CheckCircle2 className="w-5 h-5" />
          <span className="font-semibold">Suggestions</span>
          <span className="text-sm text-slate-400 dark:text-slate-500">
            ({analysis.suggestions?.length || 0} Article)
          </span>
        </div>

        <div className="space-y-6">
          {/* High Priority */}
          {suggestionsByPriority.high.length > 0 && (
            <SuggestionSection
              priority="High"
              suggestions={suggestionsByPriority.high}
              getPriorityColor={getPriorityColor}
              getPriorityBadgeColor={getPriorityBadgeColor}
              getCategoryColor={getCategoryColor}
              delay={0.4}
            />
          )}

          {/* Medium Priority */}
          {suggestionsByPriority.medium.length > 0 && (
            <SuggestionSection
              priority="Medium"
              suggestions={suggestionsByPriority.medium}
              getPriorityColor={getPriorityColor}
              getPriorityBadgeColor={getPriorityBadgeColor}
              getCategoryColor={getCategoryColor}
              delay={0.5}
            />
          )}

          {/* Low Priority */}
          {suggestionsByPriority.low.length > 0 && (
            <SuggestionSection
              priority="Low"
              suggestions={suggestionsByPriority.low}
              getPriorityColor={getPriorityColor}
              getPriorityBadgeColor={getPriorityBadgeColor}
              getCategoryColor={getCategoryColor}
              delay={0.6}
            />
          )}

          {analysis.suggestions?.length === 0 && (
              <div className="text-center py-8 text-slate-500 dark:text-slate-400">No suggestions available</div>
          )}
        </div>
      </motion.div>
    </div>
  );
}

// Proposed Clustering Component
function SuggestionSection({
  priority,
  suggestions,
  getPriorityColor,
  getPriorityBadgeColor,
  getCategoryColor,
  delay
}: {
  priority: string;
  suggestions: any[];
  getPriorityColor: (p: string) => string;
  getPriorityBadgeColor: (p: string) => string;
  getCategoryColor: (c: string) => string;
  delay: number;
}) {
  const priorityColors: Record<string, { bg: string; text: string; border: string }> = {
    'High': {
      bg: 'bg-red-100 dark:bg-red-900/50',
      text: 'text-red-700 dark:text-red-300',
      border: 'bg-red-100 dark:bg-red-900/50'
    },
    'Medium': {
      bg: 'bg-amber-100 dark:bg-amber-900/50',
      text: 'text-amber-700 dark:text-amber-300',
      border: 'bg-amber-100 dark:bg-amber-900/50'
    },
    'Low': {
      bg: 'bg-blue-100 dark:bg-blue-900/50',
      text: 'text-blue-700 dark:text-blue-300',
      border: 'bg-blue-100 dark:bg-blue-900/50'
    }
  };

  const colors = priorityColors[priority] || priorityColors['Medium'];

  return (
    <div>
      <div className="flex items-center gap-2 mb-4">
        <span className={`px-3 py-1 ${colors.bg} ${colors.text} rounded-full text-sm font-semibold`}>
          {priority}Priority (Para.{suggestions.length})
        </span>
        <div className={`flex-1 h-px ${colors.border}`}></div>
      </div>
      <div className="space-y-3">
        {suggestions.map((s: any, i: number) => (
            <motion.div
            key={`${priority}-${i}`}
            className={`p-4 rounded-xl border-2 ${getPriorityColor(priority)}`}
            initial={{ opacity: 0, x: -20 }}
            animate={{ opacity: 1, x: 0 }}
            transition={{ delay: delay + i * 0.1 }}
          >
            <div className="flex items-start gap-3 mb-2">
              <span className={`px-2 py-0.5 rounded text-xs font-semibold ${getPriorityBadgeColor(priority)}`}>
                {priority}
              </span>
              <span className={`px-2 py-0.5 rounded text-xs font-medium ${getCategoryColor(s.category || 'Other')}`}>
                {s.category || 'Other'}
              </span>
            </div>
            <div className="mb-2">
              <p className="font-semibold text-slate-900 dark:text-white mb-1">{s.issue || 'Problem description'}</p>
              <p className="text-sm leading-relaxed text-slate-700 dark:text-slate-300">{s.recommendation || s}</p>
            </div>
          </motion.div>
        ))}
      </div>
    </div>
  );
}
