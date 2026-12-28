// frontend/src/components/interviewschedule/InterviewFormModal.tsx

import React, { useState } from 'react';
import { motion } from 'framer-motion';
import { X, ChevronRight, ChevronLeft, AlertCircle, CheckCircle, Trash2 } from 'lucide-react';
import type { InterviewFormData, ParseResponse, InterviewType } from '../../types/interviewSchedule';
import { interviewScheduleApi } from '../../api/interviewSchedule';
import { EnglishDateTimePicker } from './EnglishDateTimePicker';
import dayjs from 'dayjs';

interface InterviewFormModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSubmit: (data: InterviewFormData) => Promise<void>;
  onDelete?: (id: number) => void;
  initialData?: InterviewFormData;
  mode: 'create' | 'edit';
}

type Step = 'text' | 'parse-result' | 'form';

const INTERVIEW_INVITE_EXAMPLE = `[Ali Baba] Backend development engineer invited one-sided
Candidates: Zhang San
Interview hours: 2026-04-15:19:30
Interview format: video interview (Tem meeting)
Meeting links:https://meeting.tencent.com/abc-defg-hij
Interview cycle: first round of technical
Interviewee: Mr. Lee
Note: Please join the meeting 10 minutes in advance to prepare project presentations and system design cases.`;

export const InterviewFormModal: React.FC<InterviewFormModalProps> = ({
  isOpen,
  onClose,
  onSubmit,
  onDelete,
  initialData,
  mode,
}) => {
  const [step, setStep] = useState<Step>(mode === 'edit' ? 'form' : 'text');
  const [rawText, setRawText] = useState('');
  const [parseResult, setParseResult] = useState<ParseResponse | null>(null);
  const [parsing, setParsing] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const [formData, setFormData] = useState<InterviewFormData>(initialData || {
    companyName: '',
    position: '',
    interviewTime: '',
    interviewType: 'VIDEO' as InterviewType,
    meetingLink: '',
    roundNumber: 1,
    interviewer: '',
    notes: '',
  });

  // Reset state when modal opens or mode changes
  React.useEffect(() => {
    if (isOpen) {
      setStep(mode === 'edit' ? 'form' : 'text');
      setRawText('');
      setParseResult(null);
      setSubmitError(null);
      setFormData(initialData || {
        companyName: '',
        position: '',
        interviewTime: '',
        interviewType: 'VIDEO' as InterviewType,
        meetingLink: '',
        roundNumber: 1,
        interviewer: '',
        notes: '',
      });
    }
  }, [isOpen, mode, initialData]);

  if (!isOpen) return null;

  const handleParse = async () => {
    if (!rawText.trim()) return;

    setParsing(true);
    try {
      const result = await interviewScheduleApi.parse(rawText);
      setParseResult(result);

      if (result.success && result.data) {
        setFormData({
          ...result.data,
          interviewTime: result.data.interviewTime || '',
        });
      }

      setStep('parse-result');
    } catch (error) {
      console.error('Parse failed:', error);
      setParseResult({
        success: false,
        data: null,
        confidence: 0,
        parseMethod: 'ai',
        log: 'Parsing failed, please enter manually',
      });
      setStep('parse-result');
    } finally {
      setParsing(false);
    }
  };

  const handleFormChange = (field: keyof InterviewFormData, value: any) => {
    setFormData(prev => ({ ...prev, [field]: value }));
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!formData.interviewTime) {
      setSubmitError('Please select an interview time.');
      return;
    }
    setSubmitting(true);
    setSubmitError(null);
    try {
      await onSubmit(formData);
      onClose();
    } catch (error: any) {
      console.error('Submit failed:', error);
      setSubmitError(error.message || 'Save Failed, please try again');
    } finally {
      setSubmitting(false);
    }
  };

  const handleReset = () => {
    setStep('text');
    setRawText('');
    setParseResult(null);
    setFormData({
      companyName: '',
      position: '',
      interviewTime: '',
      interviewType: 'VIDEO',
      meetingLink: '',
      roundNumber: 1,
      interviewer: '',
      notes: '',
    });
  };

  const renderTextInput = () => (
    <div className="space-y-6">
      <div className="flex items-center gap-2 mb-4">
        <div className="flex-1 h-px bg-slate-200 dark:bg-slate-700" />
        <span className="text-sm text-slate-500 dark:text-slate-400 font-medium">Select the way to add</span>
        <div className="flex-1 h-px bg-slate-200 dark:bg-slate-700" />
      </div>

      <div className="grid grid-cols-2 gap-4 mb-6">
        <motion.button
          whileHover={{ scale: 1.02 }}
          whileTap={{ scale: 0.98 }}
          type="button"
          className="p-4 rounded-xl border-2 border-primary-500 bg-primary-50 dark:bg-primary-900/20 text-left transition-all"
        >
          <div className="flex items-center gap-3 mb-2">
            <div className="w-10 h-10 rounded-lg bg-primary-500 flex items-center justify-center">
              <svg className="w-5 h-5 text-white" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M9 12h6m-6 4h6m2 5H7a2 2 0 01-2-2V5a2 2 0 012-2h5.586a1 1 0 01.707.293l5.414 5.414a1 1 0 01.293.707V19a2 2 0 01-2 2z" />
              </svg>
            </div>
            <div className="flex-1">
              <div className="font-semibold text-primary-900 dark:text-primary-100">Paste Text</div>
              <div className="text-xs text-primary-600 dark:text-primary-400">Auto-dissect interview information</div>
            </div>
          </div>
        </motion.button>

        <motion.button
          whileHover={{ scale: 1.02 }}
          whileTap={{ scale: 0.98 }}
          type="button"
          onClick={() => setStep('form')}
          className="p-4 rounded-xl border-2 border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-800 hover:border-primary-300 dark:hover:border-primary-600 text-left transition-all"
        >
          <div className="flex items-center gap-3 mb-2">
            <div className="w-10 h-10 rounded-lg bg-slate-100 dark:bg-slate-700 flex items-center justify-center">
              <svg className="w-5 h-5 text-slate-600 dark:text-slate-300" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M11 5H6a2 2 0 00-2 2v11a2 2 0 002 2h11a2 2 0 002-2v-5m-1.414-9.414a2 2 0 112.828 2.828L11.828 15H9v-2.828l8.586-8.586z" />
              </svg>
            </div>
            <div className="flex-1">
              <div className="font-semibold text-slate-900 dark:text-white">Manual input</div>
              <div className="text-xs text-slate-500 dark:text-slate-400">Fill out the details of the interview.</div>
            </div>
          </div>
        </motion.button>
      </div>

      <div>
        <div className="flex items-center justify-between mb-3">
          <label className="block text-sm font-semibold text-slate-700 dark:text-slate-300">
            Paste interview solicitation text
          </label>
          <button
            type="button"
            onClick={() => setRawText(INTERVIEW_INVITE_EXAMPLE)}
            className="text-xs font-medium text-primary-600 dark:text-primary-400 hover:text-primary-700 dark:hover:text-primary-300 transition-colors"
          >
            Use Example
          </button>
        </div>
        <textarea
          value={rawText}
          onChange={(e) => setRawText(e.target.value)}
          placeholder="Supports flying books, tweak conferences, Zoom, etc., or clicks on the upper right corner to &quot;use examples&quot; to quickly experience resolution."
          className="w-full h-48 px-4 py-3 border border-slate-200 dark:border-slate-700 rounded-xl focus:ring-2 focus:ring-primary-500 focus:border-primary-500 dark:focus:ring-primary-400 dark:focus:border-primary-400 resize-none bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 placeholder-slate-400 dark:placeholder-slate-500 transition-all"
        />
      </div>

      <div className="flex justify-end gap-3">
        <motion.button
          whileHover={{ scale: 1.02 }}
          whileTap={{ scale: 0.98 }}
          type="button"
          onClick={onClose}
          className="px-5 py-2.5 text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 rounded-xl font-medium transition-all"
        >
          Cancel
        </motion.button>
        <motion.button
          whileHover={{ scale: 1.02 }}
          whileTap={{ scale: 0.98 }}
          type="button"
          onClick={handleParse}
          disabled={!rawText.trim() || parsing}
          className="px-5 py-2.5 bg-gradient-to-r from-primary-600 to-primary-500 dark:from-primary-500 dark:to-primary-400 text-white rounded-xl font-medium shadow-lg hover:shadow-xl disabled:opacity-50 disabled:cursor-not-allowed transition-all"
        >
          {parsing ? 'Parsing...' : 'Parsing text'}
        </motion.button>
      </div>
    </div>
  );

  const renderParseResult = () => (
    <div className="space-y-6">
      {parseResult && (
        <>
          <div className={`p-5 rounded-xl border ${
            parseResult.success
              ? 'bg-gradient-to-br from-emerald-50 to-emerald-100/50 dark:from-emerald-950/50 dark:to-emerald-900/30 border-emerald-200 dark:border-emerald-700'
              : 'bg-gradient-to-br from-red-50 to-red-100/50 dark:from-red-950/50 dark:to-red-900/30 border-red-200 dark:border-red-700'
          }`}>
            <div className="flex items-center gap-3 mb-3">
              {parseResult.success ? (
                <CheckCircle className="w-5 h-5 text-emerald-600 dark:text-emerald-400" />
              ) : (
                <AlertCircle className="w-5 h-5 text-red-600 dark:text-red-400" />
              )}
              <span className="font-semibold text-lg">
                {parseResult.success ? 'Parsing successful' : 'Parsing failed'}
              </span>
              {parseResult.success && (
                <span className="text-sm text-slate-600 dark:text-slate-400 ml-auto">
                  Confidence: <span className="font-semibold text-emerald-700 dark:text-emerald-300">{(parseResult.confidence * 100).toFixed(0)}%</span>
                </span>
              )}
            </div>

            {parseResult.success && parseResult.data && (
              <div className="bg-white/80 dark:bg-slate-900/50 backdrop-blur-sm p-4 rounded-lg space-y-2.5 text-sm border border-slate-200/50 dark:border-slate-700/50">
                <div className="flex">
                  <span className="font-semibold text-slate-700 dark:text-slate-300 w-20">Company:</span>
                  <span className="text-slate-900 dark:text-slate-100 font-medium">{parseResult.data.companyName}</span>
                </div>
                <div className="flex">
                  <span className="font-semibold text-slate-700 dark:text-slate-300 w-20">Position:</span>
                  <span className="text-slate-900 dark:text-slate-100 font-medium">{parseResult.data.position}</span>
                </div>
                <div className="flex">
                  <span className="font-semibold text-slate-700 dark:text-slate-300 w-20">Time:</span>
                  <span className="text-slate-900 dark:text-slate-100 font-medium">{dayjs(parseResult.data.interviewTime).format('YYYY-MM-DD HH:mm')}</span>
                </div>
                {parseResult.data.meetingLink && (
                  <div className="flex">
                    <span className="font-semibold text-slate-700 dark:text-slate-300 w-20">Meetings:</span>
                    <span className="text-slate-900 dark:text-slate-100 font-medium truncate">{parseResult.data.meetingLink}</span>
                  </div>
                )}
              </div>
            )}
          </div>

          <details className="bg-slate-50 dark:bg-slate-800/50 p-4 rounded-xl border border-slate-200 dark:border-slate-700">
            <summary className="cursor-pointer font-semibold text-sm text-slate-700 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white transition-colors">
              Detailed Log
            </summary>
            <pre className="mt-3 text-xs overflow-auto whitespace-pre-wrap text-slate-600 dark:text-slate-400 font-mono bg-white dark:bg-slate-900 p-3 rounded-lg border border-slate-200 dark:border-slate-700">
              {parseResult.log}
            </pre>
          </details>
        </>
      )}

      <div className="flex justify-between gap-3">
        <motion.button
          whileHover={{ scale: 1.02 }}
          whileTap={{ scale: 0.98 }}
          type="button"
          onClick={() => setStep('text')}
          className="px-5 py-2.5 text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 rounded-xl font-medium flex items-center gap-2 transition-all"
        >
          <ChevronLeft className="w-4 h-4" />
          Re-input
        </motion.button>
        <motion.button
          whileHover={{ scale: 1.02 }}
          whileTap={{ scale: 0.98 }}
          type="button"
          onClick={() => setStep('form')}
          className="px-5 py-2.5 bg-gradient-to-r from-primary-600 to-primary-500 dark:from-primary-500 dark:to-primary-400 text-white rounded-xl font-medium shadow-lg hover:shadow-xl flex items-center gap-2 transition-all"
        >
          {parseResult?.success ? 'Confirm and edit' : 'Manual input'}
          <ChevronRight className="w-4 h-4" />
        </motion.button>
      </div>
    </div>
  );

  const renderForm = () => (
    <form onSubmit={handleSubmit} className="space-y-5">
      <div>
        <label className="block text-sm font-semibold text-slate-700 dark:text-slate-300 mb-2">
          Name of company <span className="text-red-500">*</span>
        </label>
        <input
          type="text"
          value={formData.companyName}
          onChange={(e) => handleFormChange('companyName', e.target.value)}
          required
          className="w-full px-4 py-3 border border-slate-200 dark:border-slate-700 rounded-xl focus:ring-2 focus:ring-primary-500 focus:border-primary-500 dark:focus:ring-primary-400 dark:focus:border-primary-400 bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 transition-all"
        />
      </div>

      <div>
        <label className="block text-sm font-semibold text-slate-700 dark:text-slate-300 mb-2">
          Role <span className="text-red-500">*</span>
        </label>
        <input
          type="text"
          value={formData.position}
          onChange={(e) => handleFormChange('position', e.target.value)}
          required
          className="w-full px-4 py-3 border border-slate-200 dark:border-slate-700 rounded-xl focus:ring-2 focus:ring-primary-500 focus:border-primary-500 dark:focus:ring-primary-400 dark:focus:border-primary-400 bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 transition-all"
        />
      </div>

      <div>
        <label htmlFor="interview-time-picker" className="block text-sm font-semibold text-slate-700 dark:text-slate-300 mb-2">
          Interview time <span className="text-red-500">*</span>
        </label>
        <EnglishDateTimePicker
          id="interview-time-picker"
          value={formData.interviewTime ? dayjs(formData.interviewTime).format('YYYY-MM-DDTHH:mm') : ''}
          onChange={(val) => {
            handleFormChange('interviewTime', val);
            if (submitError === 'Please select an interview time.') {
              setSubmitError(null);
            }
          }}
        />
      </div>

      <div>
        <label className="block text-sm font-semibold text-slate-700 dark:text-slate-300 mb-2">Form of interview</label>
        <select
          value={formData.interviewType}
          onChange={(e) => handleFormChange('interviewType', e.target.value)}
          className="w-full px-4 py-3 border border-slate-200 dark:border-slate-700 rounded-xl focus:ring-2 focus:ring-primary-500 focus:border-primary-500 dark:focus:ring-primary-400 dark:focus:border-primary-400 bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 transition-all"
        >
          <option value="VIDEO">Video interview</option>
          <option value="ONSITE">Live interview</option>
          <option value="PHONE">Telephone interview</option>
        </select>
      </div>

      <div>
        <label className="block text-sm font-semibold text-slate-700 dark:text-slate-300 mb-2">Meeting links</label>
        <input
          type="url"
          value={formData.meetingLink}
          onChange={(e) => handleFormChange('meetingLink', e.target.value)}
          className="w-full px-4 py-3 border border-slate-200 dark:border-slate-700 rounded-xl focus:ring-2 focus:ring-primary-500 focus:border-primary-500 dark:focus:ring-primary-400 dark:focus:border-primary-400 bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 transition-all"
        />
      </div>

      <div className="grid grid-cols-2 gap-4">
        <div>
          <label className="block text-sm font-semibold text-slate-700 dark:text-slate-300 mb-2">What's the first interview?</label>
          <input
            type="number"
            min="1"
            value={formData.roundNumber}
            onChange={(e) => handleFormChange('roundNumber', parseInt(e.target.value))}
            className="w-full px-4 py-3 border border-slate-200 dark:border-slate-700 rounded-xl focus:ring-2 focus:ring-primary-500 focus:border-primary-500 dark:focus:ring-primary-400 dark:focus:border-primary-400 bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 transition-all"
          />
        </div>

        <div>
          <label className="block text-sm font-semibold text-slate-700 dark:text-slate-300 mb-2">Interviewer.</label>
          <input
            type="text"
            value={formData.interviewer}
            onChange={(e) => handleFormChange('interviewer', e.target.value)}
            className="w-full px-4 py-3 border border-slate-200 dark:border-slate-700 rounded-xl focus:ring-2 focus:ring-primary-500 focus:border-primary-500 dark:focus:ring-primary-400 dark:focus:border-primary-400 bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 transition-all"
          />
        </div>
      </div>

      <div>
        <label className="block text-sm font-semibold text-slate-700 dark:text-slate-300 mb-2">Remarks</label>
        <textarea
          value={formData.notes}
          onChange={(e) => handleFormChange('notes', e.target.value)}
          rows={3}
          className="w-full px-4 py-3 border border-slate-200 dark:border-slate-700 rounded-xl focus:ring-2 focus:ring-primary-500 focus:border-primary-500 dark:focus:ring-primary-400 dark:focus:border-primary-400 bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 resize-none transition-all"
        />
      </div>

      {submitError && (
        <div className="p-4 rounded-xl bg-red-50 dark:bg-red-950/30 border border-red-200 dark:border-red-800 flex items-start gap-3 text-red-600 dark:text-red-400">
          <AlertCircle className="w-5 h-5 flex-shrink-0 mt-0.5" />
          <div className="text-sm font-medium">{submitError}</div>
        </div>
      )}

      <div className="flex justify-between pt-5 gap-3">
        {mode === 'create' && step !== 'text' ? (
          <motion.button
            whileHover={{ scale: 1.02 }}
            whileTap={{ scale: 0.98 }}
            type="button"
            onClick={handleReset}
            className="px-5 py-2.5 text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 rounded-xl font-medium transition-all"
          >
            Reset
          </motion.button>
        ) : mode === 'edit' && onDelete && initialData?.id ? (
          <motion.button
            whileHover={{ scale: 1.02 }}
            whileTap={{ scale: 0.98 }}
            type="button"
            onClick={() => onDelete(initialData.id!)}
            className="px-5 py-2.5 text-red-600 dark:text-red-400 hover:bg-red-50 dark:hover:bg-red-950/30 border border-red-200 dark:border-red-800 rounded-xl font-medium flex items-center gap-2 transition-all"
          >
            <Trash2 className="w-4 h-4" />
            Delete
          </motion.button>
        ) : null}
        <div className="flex gap-3 ml-auto">
          <motion.button
            whileHover={{ scale: 1.02 }}
            whileTap={{ scale: 0.98 }}
            type="button"
            onClick={onClose}
            className="px-5 py-2.5 text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 rounded-xl font-medium transition-all"
          >
            Cancel
          </motion.button>
          <motion.button
            whileHover={{ scale: 1.02 }}
            whileTap={{ scale: 0.98 }}
            type="submit"
            disabled={submitting}
            className="px-6 py-2.5 bg-gradient-to-r from-primary-600 to-primary-500 dark:from-primary-500 dark:to-primary-400 text-white rounded-xl font-medium shadow-lg hover:shadow-xl disabled:opacity-50 disabled:cursor-not-allowed transition-all"
          >
            {submitting ? 'Saving...' : 'Save'}
          </motion.button>
        </div>
      </div>
    </form>
  );

  return (
    <motion.div
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      exit={{ opacity: 0 }}
      className="fixed inset-0 bg-black/60 backdrop-blur-sm flex items-center justify-center z-50"
    >
      <motion.div
        initial={{ opacity: 0, scale: 0.95, y: 20 }}
        animate={{ opacity: 1, scale: 1, y: 0 }}
        exit={{ opacity: 0, scale: 0.95, y: 20 }}
        transition={{ duration: 0.2 }}
        className="bg-white/95 dark:bg-slate-900/95 backdrop-blur-xl rounded-2xl shadow-2xl w-full max-w-2xl max-h-[90vh] overflow-y-auto border border-slate-200/50 dark:border-slate-700/50"
      >
        <div className="flex items-center justify-between p-6 border-b border-slate-200 dark:border-slate-700">
          <h2 className="text-2xl font-display font-bold text-slate-900 dark:text-white">
            {mode === 'edit' ? 'Edit interview' : 'Add Interview'}
          </h2>
          <motion.button
            whileHover={{ scale: 1.1, rotate: 90 }}
            whileTap={{ scale: 0.9 }}
            onClick={onClose}
            className="p-2 text-slate-400 dark:text-slate-500 hover:text-slate-600 dark:hover:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 rounded-xl transition-all"
          >
            <X className="w-5 h-5" />
          </motion.button>
        </div>

        <div className="p-6">
          {step === 'text' && renderTextInput()}
          {step === 'parse-result' && renderParseResult()}
          {step === 'form' && renderForm()}
        </div>
      </motion.div>
    </motion.div>
  );
};
