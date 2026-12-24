import {useCallback, useEffect, useMemo, useRef, useState, useTransition} from 'react';
import {AnimatePresence, motion} from 'framer-motion';
import ReactMarkdown from 'react-markdown';
import remarkGfm from 'remark-gfm';
import {Virtuoso, type VirtuosoHandle} from 'react-virtuoso';
import {knowledgeBaseApi, type KnowledgeBaseItem, type SortOption} from '../api/knowledgebase';
import {ragChatApi, type RagChatSessionListItem} from '../api/ragChat';
import {formatDateOnly} from '../utils/date';
import DeleteConfirmDialog from '../components/DeleteConfirmDialog';
import CodeBlock from '../components/CodeBlock';
import PageHeading from '../components/PageHeading';
import {BookOpen, ChevronRight, Edit, MessageSquare, PanelRightClose, PanelRightOpen, Pin, Plus, Trash2, Upload, X} from 'lucide-react';

interface KnowledgeBaseQueryPageProps {
  onBack: () => void;
  onUpload: () => void;
}

interface Message {
  id?: number;
  type: 'user' | 'assistant';
  content: string;
  timestamp: Date;
}

interface CategoryGroup {
  name: string;
  items: KnowledgeBaseItem[];
  isExpanded: boolean;
}

type ChatPanel = 'conversations' | 'documents';

const compactPanelPosition = 'absolute inset-x-0 top-0 z-20 max-h-[min(22rem,80%)] @min-[60rem]:static @min-[60rem]:max-h-none';
const panelSurface = 'min-h-0 min-w-0 flex-col rounded-2xl border border-slate-200 bg-white p-4 shadow-lg @min-[60rem]:shadow-sm dark:border-slate-700 dark:bg-slate-800';

export default function KnowledgeBaseQueryPage({ onBack, onUpload }: KnowledgeBaseQueryPageProps) {
  // Knowledge base status
  const [knowledgeBases, setKnowledgeBases] = useState<KnowledgeBaseItem[]>([]);
  const [selectedKbIds, setSelectedKbIds] = useState<Set<number>>(new Set());
  const [loadingList, setLoadingList] = useState(true);
  const [documentsError, setDocumentsError] = useState(false);

  // Search and Sort Status
  const [searchKeyword, setSearchKeyword] = useState('');
  const [sortBy, setSortBy] = useState<SortOption>('time');
  const [expandedCategories, setExpandedCategories] = useState<Set<string>>(new Set(['Uncategorized']));

  const [desktopDocumentsOpen, setDesktopDocumentsOpen] = useState(true);
  const [compactPanel, setCompactPanel] = useState<ChatPanel | null>(null);
  const conversationsToggle = useRef<HTMLButtonElement>(null);
  const documentsToggle = useRef<HTMLButtonElement>(null);

  // Session Status
  const [sessions, setSessions] = useState<RagChatSessionListItem[]>([]);
  const [currentSessionId, setCurrentSessionId] = useState<number | null>(null);
  const [currentSessionTitle, setCurrentSessionTitle] = useState<string>('');
  const [loadingSessions, setLoadingSessions] = useState(true);
  const [sessionsError, setSessionsError] = useState(false);
  const [sessionDeleteConfirm, setSessionDeleteConfirm] = useState<{ id: number; title: string } | null>(null);
  const [editingSessionTitle, setEditingSessionTitle] = useState<{ id: number; title: string } | null>(null);
  const [newSessionTitle, setNewSessionTitle] = useState('');

  // Message Status
  const [question, setQuestion] = useState('');
  const [messages, setMessages] = useState<Message[]>([]);
  const [loading, setLoading] = useState(false);
  const [openingSession, setOpeningSession] = useState(false);
  const [chatError, setChatError] = useState<string | null>(null);

  // refs
  const virtuosoRef = useRef<VirtuosoHandle>(null);
  const conversationRequest = useRef<AbortController | null>(null);

  const [, startTransition] = useTransition();

  const loadKnowledgeBases = useCallback((order: SortOption, signal?: AbortSignal) =>
    knowledgeBaseApi.getAllKnowledgeBases(order, 'COMPLETED').then(list => {
      if (signal?.aborted) return;
      setKnowledgeBases(list);
      setDocumentsError(false);
    }).catch(err => {
      if (signal?.aborted) return;
      console.error('Failed to load list of knowledge base', err);
      setDocumentsError(true);
    }).finally(() => {
      if (!signal?.aborted) setLoadingList(false);
    }), []);

  const loadSessions = useCallback((signal?: AbortSignal) => ragChatApi.listSessions().then(list => {
      if (signal?.aborted) return;
      setSessions(list);
      setSessionsError(false);
    }).catch(err => {
      if (signal?.aborted) return;
      console.error('Loading session list failed', err);
      setSessionsError(true);
    }).finally(() => {
      if (!signal?.aborted) setLoadingSessions(false);
    }), []);

  useEffect(() => {
    const request = new AbortController();
    void loadKnowledgeBases('time', request.signal);
    void loadSessions(request.signal);
    return () => {
      request.abort();
      conversationRequest.current?.abort();
    };
  }, [loadKnowledgeBases, loadSessions]);

  const handleSearch = async () => {
    setLoadingList(true);
    setDocumentsError(false);
    if (!searchKeyword.trim()) {
      await loadKnowledgeBases(sortBy);
      return;
    }
    try {
      const list = await knowledgeBaseApi.search(searchKeyword.trim());
      setKnowledgeBases(list);
    } catch (err) {
      console.error('Failed to search knowledge base', err);
      setDocumentsError(true);
    } finally {
      setLoadingList(false);
    }
  };

  const groupedKnowledgeBases = useMemo((): CategoryGroup[] => {
    const groups: Map<string, KnowledgeBaseItem[]> = new Map();

    knowledgeBases.forEach(kb => {
      const category = kb.category || 'Uncategorized';
      if (!groups.has(category)) {
        groups.set(category, []);
      }
      groups.get(category)!.push(kb);
    });

    const result: CategoryGroup[] = [];
    const sortedCategories = Array.from(groups.keys()).sort((a, b) => {
      if (a === 'Uncategorized') return 1;
      if (b === 'Uncategorized') return -1;
      return a.localeCompare(b);
    });

    sortedCategories.forEach(name => {
      result.push({
        name,
        items: groups.get(name)!,
        isExpanded: expandedCategories.has(name),
      });
    });

    return result;
  }, [knowledgeBases, expandedCategories]);

  const toggleCategory = (category: string) => {
    setExpandedCategories(prev => {
      const next = new Set(prev);
      if (next.has(category)) {
        next.delete(category);
      } else {
        next.add(category);
      }
      return next;
    });
  };

  const closeCompactPanel = () => {
    setCompactPanel(null);
    const toggle = compactPanel === 'conversations' ? conversationsToggle : documentsToggle;
    toggle.current?.focus();
  };

  const handleToggleKb = (kbId: number) => {
    const next = new Set(selectedKbIds);
    if (next.has(kbId)) next.delete(kbId);
    else next.add(kbId);
    setSelectedKbIds(next);
    if (currentSessionId || conversationRequest.current) handleNewSession();
  };

  const handleNewSession = () => {
    conversationRequest.current?.abort();
    conversationRequest.current = null;
    setLoading(false);
    setOpeningSession(false);
    setCurrentSessionId(null);
    setCurrentSessionTitle('');
    setMessages([]);
    setChatError(null);
    if (compactPanel === 'conversations') closeCompactPanel();
  };

  const handleLoadSession = async (sessionId: number) => {
    conversationRequest.current?.abort();
    const request = new AbortController();
    conversationRequest.current = request;
    setLoading(false);
    setOpeningSession(true);
    setChatError(null);
    if (compactPanel === 'conversations') closeCompactPanel();
    try {
      const detail = await ragChatApi.getSessionDetail(sessionId, request.signal);
      if (request.signal.aborted) return;
      setCurrentSessionId(detail.id);
      setCurrentSessionTitle(detail.title);
      setSelectedKbIds(new Set(detail.knowledgeBases.map(kb => kb.id)));
      setMessages(detail.messages.map(m => ({
        id: m.id,
        type: m.type,
        content: m.content,
        timestamp: new Date(m.createdAt),
      })));
    } catch (err) {
      if (request.signal.aborted) return;
      console.error('Loading session failed', err);
      setChatError('Could not open this conversation. Select it again to retry.');
    } finally {
      if (conversationRequest.current === request) {
        conversationRequest.current = null;
        setOpeningSession(false);
      }
    }
  };

  const handleDeleteSession = async () => {
    if (!sessionDeleteConfirm) return;
    try {
      await ragChatApi.deleteSession(sessionDeleteConfirm.id);
      await loadSessions();
      if (currentSessionId === sessionDeleteConfirm.id) {
        handleNewSession();
      }
      setSessionDeleteConfirm(null);
    } catch (err) {
      console.error('Failed to delete session', err);
    }
  };

  const handleEditSessionTitle = (sessionId: number, currentTitle: string) => {
    setEditingSessionTitle({ id: sessionId, title: currentTitle });
    setNewSessionTitle(currentTitle);
  };

  const handleSaveSessionTitle = async () => {
    if (!editingSessionTitle || !newSessionTitle.trim()) return;
    try {
      await ragChatApi.updateSessionTitle(editingSessionTitle.id, newSessionTitle.trim());
      await loadSessions();
      if (currentSessionId === editingSessionTitle.id) {
        setCurrentSessionTitle(newSessionTitle.trim());
      }
      setEditingSessionTitle(null);
      setNewSessionTitle('');
    } catch (err) {
      console.error('Failed to update session title', err);
    }
  };

  const handleTogglePin = async (sessionId: number) => {
    try {
      await ragChatApi.togglePin(sessionId);
      await loadSessions();
    } catch (err) {
      console.error('Toggle top state failed', err);
    }
  };

  const formatMarkdown = (text: string): string => {
    if (!text) return '';
    return text
      // Handle line breaks
      .replace(/\\n/g, '\n')
      // Make sure the title# is free after
      .replace(/^(#{1,6})([^\s#\n])/gm, '$1 $2')
      // Ensures an orderly list of cells (e.g. 1.xx-> 1.xx)
      .replace(/^(\s*)(\d+)\.([^\s\n])/gm, '$1$2. $3')
      // Ensure that no serial table - or * is available after
      .replace(/^(\s*[-*])([^\s\n-])/gm, '$1 $2')
      // Compress surplus empty rows
      .replace(/\n{3,}/g, '\n\n');
  };

  const handleSubmitQuestion = async () => {
    if (!question.trim() || selectedKbIds.size === 0 || conversationRequest.current) return;

    const request = new AbortController();
    conversationRequest.current = request;
    const userQuestion = question.trim();
    setChatError(null);
    setQuestion('');
    setLoading(true);

    let sessionId = currentSessionId;
    let fullContent = '';
    let frame: number | undefined;
    const updateAssistantMessage = (content: string) => {
      setMessages(prev => {
        const last = prev[prev.length - 1];
        if (request.signal.aborted || last?.type !== 'assistant') return prev;
        return [...prev.slice(0, -1), { ...last, content }];
      });
    };

    try {
      if (!sessionId) {
        const session = await ragChatApi.createSession(Array.from(selectedKbIds), undefined, request.signal);
        if (request.signal.aborted) return;
        sessionId = session.id;
        setCurrentSessionId(sessionId);
        setCurrentSessionTitle(session.title);
      }
      const timestamp = new Date();
      setMessages(prev => request.signal.aborted ? prev : [
        ...prev,
        { type: 'user', content: userQuestion, timestamp },
        { type: 'assistant', content: '', timestamp },
      ]);
      await ragChatApi.sendMessageStream(
        sessionId,
        userQuestion,
        (chunk: string) => {
          if (request.signal.aborted) return;
          fullContent += chunk;
          if (frame !== undefined) cancelAnimationFrame(frame);
          frame = requestAnimationFrame(() => {
            frame = undefined;
            startTransition(() => updateAssistantMessage(fullContent));
          });
        },
        () => {
          if (request.signal.aborted) return;
          updateAssistantMessage(fullContent);
          void loadSessions();
        },
        (error: Error) => {
          if (request.signal.aborted) return;
          console.error('Could not stream the answer:', error);
          updateAssistantMessage(fullContent || error.message || 'Answer failed. Try again.');
        },
        request.signal
      );
    } catch (err) {
      if (request.signal.aborted) return;
      if (sessionId) {
        console.error('Could not stream the answer:', err);
        updateAssistantMessage(fullContent || 'Answer failed. Try again.');
        return;
      }
      console.error('Failed to start the conversation:', err);
      setChatError('Could not start the conversation. Try again.');
      setQuestion(userQuestion);
    } finally {
      if (frame !== undefined) cancelAnimationFrame(frame);
      if (conversationRequest.current === request) {
        conversationRequest.current = null;
        setLoading(false);
      }
    }
  };

  const formatFileSize = (bytes: number): string => {
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
  };

  const formatTimeAgo = (dateStr: string): string => {
    const date = new Date(dateStr);
    const now = new Date();
    const diff = now.getTime() - date.getTime();
    const minutes = Math.floor(diff / 60000);
    const hours = Math.floor(diff / 3600000);
    const days = Math.floor(diff / 86400000);

    if (minutes < 1) return 'Just now';
    if (minutes < 60) return `${minutes} min ago`;
    if (hours < 24) return hours === 1 ? '1 hour ago' : `${hours} hours ago`;
    if (days < 7) return days === 1 ? 'Yesterday' : String(days) + ' days ago';
    return formatDateOnly(dateStr);
  };

  return (
    <div
      className="@container mx-auto flex h-[calc(100dvh-5.5rem)] min-h-[30rem] min-w-0 max-w-7xl flex-col sm:h-[calc(100dvh-6.5rem)] lg:h-[calc(100dvh-5rem)]"
      onKeyDown={(event) => {
        if (event.key === 'Escape' && compactPanel && !editingSessionTitle && !sessionDeleteConfirm) {
          closeCompactPanel();
        }
      }}
    >
      <PageHeading
        title="Knowledge Chat"
        description="Ask questions about your documents and see the sources."
        icon={<MessageSquare className="size-6" />}
        actions={
          <>
            <button type="button" onClick={onUpload} className="inline-flex min-h-10 items-center gap-2 rounded-xl bg-primary-600 px-4 text-sm font-medium text-white transition-colors hover:bg-primary-700">
              <Upload className="size-4" aria-hidden="true" />
              Upload Document
            </button>
            <button type="button" onClick={onBack} className="inline-flex min-h-10 items-center rounded-xl border border-slate-200 bg-white px-4 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50 dark:border-slate-600 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700">
              Back to Knowledge Base
            </button>
          </>
        }
      />
      <div className="mb-3 flex shrink-0 flex-wrap gap-2 @min-[60rem]:hidden" role="group" aria-label="Chat panels">
        <button
          ref={conversationsToggle}
          type="button"
          aria-controls="chat-conversations"
          aria-expanded={compactPanel === 'conversations'}
          onClick={() => setCompactPanel(panel => panel === 'conversations' ? null : 'conversations')}
          className="inline-flex min-h-10 items-center gap-2 rounded-lg border border-slate-200 bg-white px-3 text-sm font-medium text-slate-700 hover:bg-slate-50 aria-expanded:border-primary-400 aria-expanded:bg-primary-50 aria-expanded:text-primary-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700 dark:aria-expanded:bg-primary-900/30 dark:aria-expanded:text-primary-300"
        >
          <MessageSquare className="size-4" aria-hidden="true" />
          Conversations
        </button>
        <button
          ref={documentsToggle}
          type="button"
          aria-controls="chat-documents"
          aria-expanded={compactPanel === 'documents'}
          onClick={() => setCompactPanel(panel => panel === 'documents' ? null : 'documents')}
          className="inline-flex min-h-10 items-center gap-2 rounded-lg border border-slate-200 bg-white px-3 text-sm font-medium text-slate-700 hover:bg-slate-50 aria-expanded:border-primary-400 aria-expanded:bg-primary-50 aria-expanded:text-primary-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700 dark:aria-expanded:bg-primary-900/30 dark:aria-expanded:text-primary-300"
        >
          <BookOpen className="size-4" aria-hidden="true" />
          Documents
          {selectedKbIds.size > 0 && <span className="rounded-full bg-primary-100 px-1.5 text-xs text-primary-700 dark:bg-primary-900/50 dark:text-primary-200">{selectedKbIds.size}</span>}
        </button>
      </div>

      <div
        className={`relative grid min-h-0 min-w-0 flex-1 grid-cols-[minmax(0,1fr)] gap-4 ${desktopDocumentsOpen
          ? '@min-[60rem]:grid-cols-[16rem_minmax(0,1fr)_17.5rem]'
          : '@min-[60rem]:grid-cols-[16rem_minmax(0,1fr)_2.5rem]'}`}
      >
        <section
          id="chat-conversations"
          aria-labelledby="chat-conversations-heading"
          className={`${panelSurface} ${compactPanelPosition} ${compactPanel === 'conversations' ? 'flex' : 'hidden'} @min-[60rem]:flex`}
        >
            <div className="mb-3 flex shrink-0 items-center justify-between gap-2">
              <h2 id="chat-conversations-heading" className="text-base font-semibold text-slate-800 dark:text-white">Conversations</h2>
              <div className="flex items-center gap-1">
                <button
                  type="button"
                  onClick={handleNewSession}
                  disabled={selectedKbIds.size === 0}
                  className="rounded-lg p-2 text-primary-600 transition-colors hover:bg-primary-50 disabled:cursor-not-allowed disabled:opacity-50 dark:text-primary-300 dark:hover:bg-primary-900/30"
                  aria-label="New conversation"
                  title="New conversation"
                >
                  <Plus className="size-4" aria-hidden="true" />
                </button>
                <button
                  type="button"
                  onClick={closeCompactPanel}
                  aria-label="Close conversations"
                  className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 @min-[60rem]:hidden dark:text-slate-300 dark:hover:bg-slate-700"
                >
                  <X className="size-4" aria-hidden="true" />
                </button>
              </div>
            </div>

            <div className="min-h-0 flex-1 overflow-y-auto overscroll-contain">
              {loadingSessions ? (
                <p className="py-4 text-center text-sm text-slate-500 dark:text-slate-400" role="status">Loading conversations…</p>
              ) : sessionsError ? (
                <div className="space-y-2 py-4 text-center text-sm text-slate-500 dark:text-slate-400" role="alert">
                  <p>Could not load conversations.</p>
                  <button type="button" onClick={() => {
                    setLoadingSessions(true);
                    setSessionsError(false);
                    void loadSessions();
                  }} className="font-medium text-primary-700 hover:underline dark:text-primary-300">Try again</button>
                </div>
              ) : sessions.length === 0 ? (
                <p className="py-4 text-center text-sm text-slate-500 dark:text-slate-400">
                  Your conversations will appear here.
                </p>
              ) : (
                <div className="space-y-2">
                  {sessions.map((session) => (
                    <div
                      key={session.id}
                      className={`flex items-center gap-1 rounded-lg border px-2.5 py-2 transition-colors ${currentSessionId === session.id
                        ? 'border-primary-300 bg-primary-50 dark:border-primary-700 dark:bg-primary-900/30'
                        : 'border-transparent bg-slate-50 hover:bg-slate-100 dark:bg-slate-700/50 dark:hover:bg-slate-700'
                      }`}
                    >
                      <button
                        type="button"
                        onClick={() => void handleLoadSession(session.id)}
                        aria-current={currentSessionId === session.id || undefined}
                        className="min-w-0 flex-1 rounded text-left focus-visible:outline-2 focus-visible:outline-primary-500"
                        title={session.title}
                      >
                        <span className="flex items-center gap-1.5">
                          {session.isPinned && <Pin className="size-3.5 shrink-0 text-primary-600 dark:text-primary-300" aria-hidden="true" />}
                          <span className="truncate text-sm font-medium text-slate-800 dark:text-white">{session.title}</span>
                        </span>
                        <span className="mt-1 block text-xs leading-relaxed text-slate-500 dark:text-slate-400">
                          {session.messageCount} {session.messageCount === 1 ? 'message' : 'messages'} · {formatTimeAgo(session.updatedAtInstant ?? session.updatedAt)}
                        </span>
                      </button>
                      <div className="flex shrink-0 items-center gap-0.5">
                        <button
                          type="button"
                          onClick={() => void handleTogglePin(session.id)}
                          className="rounded p-1.5 text-slate-500 hover:text-primary-600 dark:text-slate-300 dark:hover:text-primary-300"
                          title={session.isPinned ? 'Unpin conversation' : 'Pin conversation'}
                          aria-label={session.isPinned ? 'Unpin conversation' : 'Pin conversation'}
                        >
                          <Pin className={`size-3.5 ${session.isPinned ? 'fill-primary-500 text-primary-500' : ''}`} aria-hidden="true" />
                        </button>
                        <button
                          type="button"
                          onClick={() => handleEditSessionTitle(session.id, session.title)}
                          className="rounded p-1.5 text-slate-500 hover:text-primary-600 dark:text-slate-300 dark:hover:text-primary-300"
                          title="Rename conversation"
                          aria-label="Rename conversation"
                        >
                          <Edit className="size-3.5" aria-hidden="true" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setSessionDeleteConfirm({ id: session.id, title: session.title })}
                          className="rounded p-1.5 text-slate-500 hover:text-red-600 dark:text-slate-300 dark:hover:text-red-400"
                          title="Delete conversation"
                          aria-label="Delete conversation"
                        >
                          <Trash2 className="size-3.5" aria-hidden="true" />
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
        </section>

        <section aria-label="Conversation" className="flex min-h-0 min-w-0 flex-col rounded-2xl border border-slate-200 bg-white shadow-sm dark:border-slate-700 dark:bg-slate-800">
            {chatError && <p role="alert" className="mx-4 mt-3 shrink-0 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700 dark:bg-red-900/30 dark:text-red-300">{chatError}</p>}
            {openingSession && <p role="status" className="px-4 py-2 text-sm text-slate-500 dark:text-slate-300">Opening conversation…</p>}
            {selectedKbIds.size > 0 && (
                <div className="shrink-0 border-b border-slate-200 p-4 dark:border-slate-700">
                  <h2 className="break-words text-base font-semibold text-slate-800 dark:text-white">
                    {currentSessionTitle || 'New conversation'}
                  </h2>
                  <div className="mt-2 flex flex-wrap gap-1.5">
                    {Array.from(selectedKbIds).map(kbId => {
                      const kb = knowledgeBases.find(item => item.id === kbId);
                      return kb ? (
                        <span key={kbId} className="max-w-full truncate rounded-full bg-primary-50 px-2 py-0.5 text-xs text-primary-700 dark:bg-primary-900/30 dark:text-primary-300" title={kb.name}>
                          {kb.name}
                        </span>
                      ) : null;
                    })}
                  </div>
                </div>
            )}

            <div className="relative min-h-0 flex-1" aria-label="Messages" role="region" aria-busy={openingSession}>
              {messages.length === 0 ? (
                <div className="absolute inset-0 flex flex-col items-center justify-center px-4 text-center">
                  <MessageSquare className="mb-3 size-6 text-primary-500" aria-hidden="true" />
                  <p className="font-medium text-slate-700 dark:text-slate-200">
                    {selectedKbIds.size ? 'Ask your first question' : 'Select a document to start a conversation'}
                  </p>
                  {selectedKbIds.size === 0 && (
                    <button
                      type="button"
                      onClick={() => setCompactPanel('documents')}
                      className="mt-2 text-sm font-medium text-primary-700 hover:underline @min-[60rem]:hidden dark:text-primary-300"
                    >Choose documents</button>
                  )}
                </div>
              ) : (
                <Virtuoso
                  ref={virtuosoRef}
                  data={messages}
                  initialTopMostItemIndex={messages.length - 1}
                  followOutput="smooth"
                  className="h-full w-full"
                  itemContent={(index, msg) => (
                    <div className="px-3 pb-3 first:pt-3 sm:px-4 sm:pb-4 sm:first:pt-4">
                      <div className={`flex ${msg.type === 'user' ? 'justify-end' : 'justify-start'}`}>
                        <div className={`min-w-0 rounded-2xl px-3 py-2.5 [overflow-wrap:anywhere] sm:px-4 sm:py-3 ${msg.type === 'user'
                          ? 'max-w-[90%] bg-primary-600 text-white sm:max-w-[85%]'
                          : 'max-w-full border border-slate-200 bg-slate-50 text-slate-800 dark:border-slate-700 dark:bg-slate-900/40 dark:text-slate-100'
                        }`}>
                          {msg.type === 'user' ? (
                            <p className="whitespace-pre-wrap text-sm leading-relaxed">{msg.content}</p>
                          ) : (
                            <div className="prose prose-slate prose-sm max-w-none dark:prose-invert">
                              <ReactMarkdown
                                remarkPlugins={[remarkGfm]}
                                components={{
                                  code: ({ className, children }) => {
                                    const match = /language-(\w+)/.exec(className || '');
                                    return match ? (
                                      <CodeBlock language={match[1]}>{String(children).replace(/\n$/, '')}</CodeBlock>
                                    ) : (
                                      <code className="rounded-md bg-slate-200 px-1 py-0.5 font-normal text-primary-700 dark:bg-slate-700 dark:text-primary-300">{children}</code>
                                    );
                                  },
                                  pre: ({ children }) => <>{children}</>,
                                  table: ({ children }) => <div className="overflow-x-auto"><table>{children}</table></div>,
                                }}
                              >
                                {formatMarkdown(msg.content)}
                              </ReactMarkdown>
                              {loading && index === messages.length - 1 && (
                                <span role="status" className="text-xs text-slate-500 dark:text-slate-400">Generating answer…</span>
                              )}
                            </div>
                          )}
                        </div>
                      </div>
                    </div>
                  )}
                />
              )}
            </div>

            <form
              className="flex shrink-0 items-center gap-2 border-t border-slate-200 p-3 sm:p-4 dark:border-slate-700"
              onSubmit={(event) => {
                event.preventDefault();
                void handleSubmitQuestion();
              }}
            >
              <input
                type="text"
                aria-label="Ask a question"
                value={question}
                onChange={(event) => setQuestion(event.target.value)}
                onKeyDown={(event) => {
                  if (event.key === 'Enter' && (event.shiftKey || event.nativeEvent.isComposing)) event.preventDefault();
                }}
                placeholder={selectedKbIds.size ? 'Ask a question…' : 'Select a document to ask a question'}
                className="min-w-0 flex-1 rounded-xl border border-slate-200 bg-white px-3 py-2.5 text-sm text-slate-900 placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-primary-500 dark:border-slate-600 dark:bg-slate-700 dark:text-white"
                disabled={selectedKbIds.size === 0 || loading || openingSession}
              />
              <button
                type="submit"
                disabled={!question.trim() || selectedKbIds.size === 0 || loading || openingSession}
                className="min-h-10 shrink-0 rounded-xl bg-primary-600 px-4 text-sm font-medium text-white transition-colors hover:bg-primary-700 disabled:cursor-not-allowed disabled:opacity-50"
              >
                Send
              </button>
            </form>
        </section>

        <section
          id="chat-documents"
          aria-labelledby="chat-documents-heading"
          className={`${panelSurface} ${compactPanelPosition} ${compactPanel === 'documents' ? 'flex' : 'hidden'} ${desktopDocumentsOpen ? '@min-[60rem]:flex' : '@min-[60rem]:hidden'}`}
        >
          <div className="mb-3 flex shrink-0 items-center justify-between gap-2">
            <h2 id="chat-documents-heading" className="text-base font-semibold text-slate-800 dark:text-white">Documents</h2>
            <button
              type="button"
              onClick={closeCompactPanel}
              aria-label="Close documents"
              className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 @min-[60rem]:hidden dark:text-slate-300 dark:hover:bg-slate-700"
            >
              <X className="size-4" aria-hidden="true" />
            </button>
            <button
              type="button"
              onClick={() => setDesktopDocumentsOpen(false)}
              aria-label="Hide documents"
              title="Hide documents"
              className="hidden rounded-lg p-2 text-slate-500 hover:bg-slate-100 @min-[60rem]:inline-flex dark:text-slate-300 dark:hover:bg-slate-700"
            >
              <PanelRightClose className="size-4" aria-hidden="true" />
            </button>
          </div>

          <form className="mb-2 flex shrink-0 gap-2" onSubmit={(event) => {
            event.preventDefault();
            void handleSearch();
          }}>
            <input
              type="search"
              aria-label="Search documents"
              value={searchKeyword}
              onChange={(event) => setSearchKeyword(event.target.value)}
              placeholder="Search documents"
              className="min-w-0 flex-1 rounded-lg border border-slate-200 bg-white px-2.5 py-2 text-sm text-slate-900 placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-primary-500 dark:border-slate-600 dark:bg-slate-700 dark:text-white"
            />
            <button type="submit" className="shrink-0 rounded-lg bg-primary-600 px-3 text-sm font-medium text-white hover:bg-primary-700">
              Search
            </button>
          </form>

          <select
            aria-label="Sort documents"
            value={sortBy}
            onChange={(event) => {
              const order = event.target.value as SortOption;
              setSortBy(order);
              setSearchKeyword('');
              setLoadingList(true);
              setDocumentsError(false);
              void loadKnowledgeBases(order);
            }}
            className="mb-3 w-full shrink-0 rounded-lg border border-slate-200 bg-white px-2 py-2 text-xs text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary-500 dark:border-slate-600 dark:bg-slate-700 dark:text-slate-200"
          >
            <option value="time">Most recent</option>
            <option value="size">Largest files</option>
            <option value="access">Most viewed</option>
            <option value="question">Most questions</option>
          </select>

          <div className="min-h-0 flex-1 overflow-y-auto overscroll-contain">
            {loadingList ? (
              <p className="py-4 text-center text-sm text-slate-500 dark:text-slate-400" role="status">Loading documents…</p>
            ) : documentsError ? (
              <div className="space-y-2 py-4 text-center text-sm text-slate-500 dark:text-slate-400" role="alert">
                <p>Could not load documents.</p>
                <button type="button" onClick={() => void handleSearch()} className="font-medium text-primary-700 hover:underline dark:text-primary-300">Try again</button>
              </div>
            ) : knowledgeBases.length === 0 ? (
              <div className="space-y-2 py-4 text-center text-sm text-slate-500 dark:text-slate-400">
                <p>{searchKeyword.trim() ? 'No matching documents' : 'No indexed documents yet'}</p>
                {!searchKeyword.trim() && (
                  <button type="button" onClick={onUpload} className="font-medium text-primary-700 hover:underline dark:text-primary-300">
                    Upload a document
                  </button>
                )}
              </div>
            ) : (
              <div className="space-y-2">
                {groupedKnowledgeBases.map(group => (
                  <div key={group.name} className="overflow-hidden rounded-lg border border-slate-200 dark:border-slate-700">
                    <button
                      type="button"
                      onClick={() => toggleCategory(group.name)}
                      aria-expanded={group.isExpanded}
                      className="flex w-full items-center justify-between gap-2 bg-slate-50 px-3 py-2 text-left text-sm font-medium text-slate-700 hover:bg-slate-100 dark:bg-slate-700/50 dark:text-slate-200 dark:hover:bg-slate-700"
                    >
                      <span className="flex min-w-0 items-center gap-2">
                        <ChevronRight className={`size-3.5 shrink-0 text-slate-400 transition-transform ${group.isExpanded ? 'rotate-90' : ''}`} aria-hidden="true" />
                        <span className="truncate">{group.name}</span>
                      </span>
                      <span className="text-xs text-slate-500 dark:text-slate-400">{group.items.length}</span>
                    </button>

                    {group.isExpanded && (
                      <div className="space-y-1 p-2">
                        {group.items.map(kb => (
                          <label
                            key={kb.id}
                            className={`flex cursor-pointer items-start gap-2 rounded-lg border p-2 transition-colors ${selectedKbIds.has(kb.id)
                              ? 'border-primary-300 bg-primary-50 dark:border-primary-700 dark:bg-primary-900/30'
                              : 'border-transparent hover:bg-slate-50 dark:hover:bg-slate-700'}`}
                          >
                            <input
                              type="checkbox"
                              aria-label={kb.name}
                              checked={selectedKbIds.has(kb.id)}
                              onChange={() => handleToggleKb(kb.id)}
                              className="mt-0.5 size-4 shrink-0 accent-primary-600"
                            />
                            <span className="min-w-0">
                              <span className="block truncate text-sm font-medium text-slate-800 dark:text-white" title={kb.name}>{kb.name}</span>
                              <span className="block text-xs text-slate-500 dark:text-slate-400">{formatFileSize(kb.fileSize)}</span>
                            </span>
                          </label>
                        ))}
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}
          </div>
        </section>

        {!desktopDocumentsOpen && (
          <button
            type="button"
            onClick={() => setDesktopDocumentsOpen(true)}
            aria-label="Show documents"
            title="Show documents"
            className="hidden items-center justify-center rounded-2xl border border-slate-200 bg-white text-slate-500 shadow-sm hover:bg-slate-50 @min-[60rem]:flex dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
          >
            <PanelRightOpen className="size-4" aria-hidden="true" />
          </button>
        )}
      </div>

      {/* Delete session to confirm window */}
      <DeleteConfirmDialog
        open={!!sessionDeleteConfirm}
        item={sessionDeleteConfirm ? { id: 0, title: sessionDeleteConfirm.title } : null}
        itemType="Conversation"
        onConfirm={handleDeleteSession}
        onCancel={() => setSessionDeleteConfirm(null)}
      />

      {/* Edit Session Titles */}
      <AnimatePresence>
        {editingSessionTitle && (
          <>
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              onClick={() => {
                setEditingSessionTitle(null);
                setNewSessionTitle('');
              }}
              className="fixed inset-0 bg-black/50 backdrop-blur-sm z-50"
            />
            <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
              <motion.div
                initial={{ opacity: 0, scale: 0.95, y: 20 }}
                animate={{ opacity: 1, scale: 1, y: 0 }}
                exit={{ opacity: 0, scale: 0.95, y: 20 }}
                onClick={(e) => e.stopPropagation()}
                className="bg-white dark:bg-slate-800 rounded-2xl shadow-2xl max-w-md w-full p-6 border border-slate-100 dark:border-slate-700"
              >
                <h3 className="text-xl font-bold text-slate-900 dark:text-white mb-4">Rename conversation</h3>
                <input
                  type="text"
                  value={newSessionTitle}
                  onChange={(e) => setNewSessionTitle(e.target.value)}
                  onKeyDown={(e) => e.key === 'Enter' && handleSaveSessionTitle()}
                  aria-label="Conversation title"
                  placeholder="Enter a new title"
                  className="w-full px-4 py-3 text-sm border border-slate-200 dark:border-slate-600 rounded-xl focus:outline-none focus:ring-2 focus:ring-primary-500 mb-4 bg-white dark:bg-slate-700 text-slate-900 dark:text-white placeholder-slate-400"
                  autoFocus
                />
                <div className="flex justify-end gap-3">
                  <button
                    onClick={() => {
                      setEditingSessionTitle(null);
                      setNewSessionTitle('');
                    }}
                    className="px-4 py-2 text-sm text-slate-600 dark:text-slate-400 hover:text-slate-800 dark:hover:text-white"
                  >
                    Cancel
                  </button>
                  <button
                    onClick={handleSaveSessionTitle}
                    disabled={!newSessionTitle.trim()}
                    className="px-4 py-2 text-sm bg-primary-500 text-white rounded-lg hover:bg-primary-600 disabled:opacity-50"
                  >
                    Save
                  </button>
                </div>
              </motion.div>
            </div>
          </>
        )}
      </AnimatePresence>
    </div>
  );
}
