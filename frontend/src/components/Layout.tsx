import {Link, Outlet, useLocation, useNavigate} from 'react-router-dom';
import {motion} from 'framer-motion';
import {BookOpen, Calendar, ChevronRight, Database, FileStack, Menu, MessageSquare, Moon, Settings, Sparkles, Sun, Users, X} from 'lucide-react';
import {useTheme} from '../hooks/useTheme';
import {useRef, useState} from 'react';
import UnifiedInterviewModal, {UnifiedInterviewConfig} from './UnifiedInterviewModal';
import {ROUTES} from '../constants/routes';
import { createUuid } from '../utils/uuid';

interface NavItem {
  id: string;
  path: string;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
  description?: string;
}

interface NavGroup {
  id: string;
  title: string;
  items: NavItem[];
}

export default function Layout() {
  const location = useLocation();
  const currentPath = location.pathname;
  const {theme, toggleTheme} = useTheme();
  const navigate = useNavigate();
  const [navigationOpen, setNavigationOpen] = useState(false);
  const menuButton = useRef<HTMLButtonElement>(null);
  const [interviewModalPreset, setInterviewModalPreset] = useState<{
    defaultMode: 'text' | 'voice';
    defaultResumeId?: number;
    title: string;
    subtitle: string;
    startButtonText: string;
  } | null>(null);

  const openInterviewModalWithResume = (resumeId: number) => {
    setInterviewModalPreset({
      defaultMode: 'text',
      defaultResumeId: resumeId,
      title: 'Start a mock interview',
      subtitle: 'Choose your interview settings',
      startButtonText: 'Start Interview',
    });
  };

  const handleInterviewStart = (config: UnifiedInterviewConfig) => {
    setInterviewModalPreset(null);
    if (config.mode === 'text') {
      navigate(ROUTES.interviewCreate(createUuid()), {
        state: {
          resumeId: config.resumeId,
          interviewConfig: {
            skillId: config.skillId,
            difficulty: config.difficulty,
            questionCount: config.questionCount,
            llmProvider: config.llmProvider,
          },
        },
      });
      return;
    }

    const params = new URLSearchParams({
      skillId: config.skillId,
      difficulty: config.difficulty,
    });
    navigate(`/voice-interview?${params.toString()}`, {
      state: {
        voiceConfig: {
          skillId: config.skillId,
          difficulty: config.difficulty,
          techEnabled: true,
          projectEnabled: true,
          hrEnabled: true,
          plannedDuration: config.plannedDuration,
          resumeId: config.resumeId,
          llmProvider: config.llmProvider,
        },
      },
    });
  };

  // Navigation items organized by business module
  const navGroups: NavGroup[] = [
    {
      id: 'interview',
      title: 'Interview Preparation',
      items: [
        { id: 'resumes', path: '/history', label: 'Resume Review', icon: FileStack, description: 'Upload and review' },
        { id: 'interview-hub', path: '/interview-hub', label: 'Mock Interview', icon: Sparkles, description: 'Text and voice practice' },
        { id: 'interviews', path: '/interviews', label: 'Interview History', icon: Users, description: 'Review past interviews' },
        { id: 'interview-schedule', path: '/interview-schedule', label: 'Interview Schedule', icon: Calendar, description: 'Upcoming interviews' },
      ],
    },
    {
      id: 'knowledge',
      title: 'Knowledge Base',
      items: [
        { id: 'kb-manage', path: '/knowledgebase', label: 'Knowledge Base', icon: Database, description: 'Manage documents' },
        { id: 'kb-interview', path: '/knowledgebase-interview', label: 'Knowledge-Base Interview', icon: BookOpen, description: 'Practice question bank' },
        { id: 'chat', path: '/knowledgebase/chat', label: 'Knowledge Chat', icon: MessageSquare, description: 'Ask about documents' },
      ],
    },
    {
      id: 'system',
      title: 'System',
      items: [
        { id: 'settings', path: '/settings', label: 'Settings', icon: Settings, description: 'Models and voice' },
      ],
    },
  ];

  // Determining whether the current page matches the navigation entry
  const isActive = (path: string) => {
    if (path.startsWith('#')) return false;
    if (path === '/history') {
      return currentPath === '/history'
        || currentPath === '/'
        || currentPath.startsWith('/history/')
        || currentPath === '/upload';
    }
    if (path === '/interview-hub') {
      return currentPath === '/interview-hub'
        || currentPath === ROUTES.interview
        || currentPath.startsWith('/interview/')
        || currentPath.startsWith('/voice-interview');
    }
    if (path === '/knowledgebase') {
      return currentPath === '/knowledgebase' || currentPath === '/knowledgebase/upload';
    }
    return currentPath.startsWith(path);
  };

  return (
    <div
      className="flex min-h-dvh flex-col bg-gradient-to-br from-slate-50 to-indigo-50 lg:flex-row dark:from-slate-900 dark:to-slate-800"
      onKeyDown={(event) => {
        if (event.key === 'Escape' && navigationOpen && menuButton.current?.getClientRects().length) {
          setNavigationOpen(false);
          menuButton.current.focus();
        }
      }}
    >
      <header className="sticky top-0 z-40 flex h-14 shrink-0 items-center justify-between border-b border-slate-100 bg-white px-4 sm:px-6 lg:hidden dark:border-slate-700 dark:bg-slate-900">
        <Link to="/history" onClick={() => setNavigationOpen(false)} className="flex items-center gap-2 font-bold text-slate-800 dark:text-white">
          <Sparkles className="size-5 text-primary-500" aria-hidden="true" />
          AI Interview
        </Link>
        <button
          ref={menuButton}
          type="button"
          aria-expanded={navigationOpen}
          aria-controls="primary-navigation"
          onClick={() => setNavigationOpen(open => !open)}
          className="inline-flex min-h-10 items-center gap-2 rounded-lg px-3 text-sm font-medium text-slate-600 hover:bg-slate-100 focus-visible:ring-2 focus-visible:ring-primary-500 dark:text-slate-300 dark:hover:bg-slate-800"
        >
          {navigationOpen ? <X className="size-4" aria-hidden="true" /> : <Menu className="size-4" aria-hidden="true" />}
          Menu
        </button>
      </header>

      {/* Left Sidebar */}
      <aside id="primary-navigation" className={`${navigationOpen ? 'flex' : 'hidden'} fixed left-0 top-14 z-30 max-h-[calc(100dvh-3.5rem)] w-full max-w-80 flex-col border-b border-r border-slate-100 bg-white shadow-lg lg:top-0 lg:z-50 lg:flex lg:h-dvh lg:max-h-none lg:w-64 lg:border-b-0 lg:shadow-none dark:border-slate-700 dark:bg-slate-900`}>
        {/* Logo */}
        <div className="hidden items-center justify-between border-b border-slate-100 p-6 lg:flex dark:border-slate-700">
          <Link to="/history" className="flex items-center gap-3">
            <div className="w-10 h-10 bg-gradient-to-br from-primary-500 to-primary-600 rounded-xl flex items-center justify-center text-white shadow-lg shadow-primary-500/30">
              <Sparkles className="w-5 h-5" />
            </div>
            <div>
              <span className="text-lg font-bold text-slate-800 dark:text-white tracking-tight block">AI Interview</span>
              <span className="text-xs text-slate-400 dark:text-slate-500">Interview practice</span>
            </div>
          </Link>
        </div>

        {/* Theme Switch button */}
        <div className="px-4 py-2 lg:pt-2">
          <button
            type="button"
            onClick={toggleTheme}
            className="w-full flex items-center justify-center gap-2 px-3 py-2 rounded-lg bg-slate-100 dark:bg-slate-800 text-slate-600 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700 transition-colors"
          >
            {theme === 'dark' ? (
              <>
                <Sun className="w-4 h-4" />
                <span className="text-sm font-medium">Light Mode</span>
              </>
            ) : (
              <>
                <Moon className="w-4 h-4" />
                <span className="text-sm font-medium">Dark Mode</span>
              </>
            )}
          </button>
        </div>

        {/* Navigation Menu */}
        <nav aria-label="Main navigation" className="min-h-0 flex-1 overflow-y-auto p-4">
          <div className="space-y-6">
            {navGroups.map((group) => (
              <div key={group.id}>
                <div className="px-3 mb-2">
                  <span className="text-xs font-semibold text-slate-400 dark:text-slate-500 uppercase tracking-wider">
                    {group.title}
                  </span>
                </div>
                <div className="space-y-1">
                  {group.items.map((item) => {
                    const active = isActive(item.path);

                    return (
                      <Link
                        key={item.id}
                        to={item.path}
                        aria-current={active ? 'page' : undefined}
                        onClick={() => setNavigationOpen(false)}
                        className={`group relative flex items-center gap-3 px-3 py-2.5 rounded-xl transition-all duration-200
                          ${active
                            ? 'bg-primary-50 dark:bg-primary-900/30 text-primary-600 dark:text-primary-400'
                            : 'text-slate-600 dark:text-slate-400 hover:bg-slate-50 dark:hover:bg-slate-800 hover:text-slate-900 dark:hover:text-white'
                          }`}
                      >
                        <div className={`w-9 h-9 rounded-lg flex items-center justify-center transition-colors
                          ${active
                            ? 'bg-primary-100 dark:bg-primary-900/50 text-primary-600 dark:text-primary-400'
                            : 'bg-slate-100 dark:bg-slate-800 text-slate-500 dark:text-slate-400 group-hover:bg-slate-200 dark:group-hover:bg-slate-700 group-hover:text-slate-700 dark:group-hover:text-white'
                          }`}
                        >
                          <item.icon className="w-5 h-5" />
                        </div>
                        <div className="flex-1 min-w-0">
                          <span className={`text-sm block ${active ? 'font-semibold' : 'font-medium'}`}>
                            {item.label}
                          </span>
                          {item.description && (
                            <span className="text-xs text-slate-400 dark:text-slate-500 truncate block">
                              {item.description}
                            </span>
                          )}
                        </div>
                        {active && <ChevronRight className="w-4 h-4 text-primary-400" />}
                      </Link>
                    );
                  })}
                </div>
              </div>
            ))}
          </div>
        </nav>

        {/* Bottom Information */}
        <div className="hidden border-t border-slate-100 p-4 lg:block dark:border-slate-700">
          <div className="px-3 py-2 bg-gradient-to-r from-primary-50 to-indigo-50 dark:from-primary-900/30 dark:to-slate-800 rounded-xl">
            <p className="text-xs text-primary-600 dark:text-primary-400 font-medium">AI Interview Assistant v1.0</p>
            <p className="text-xs text-slate-400 dark:text-slate-500 mt-0.5">Powered by AI</p>
          </div>
        </div>
      </aside>

      {/* Main Content Area */}
      <main className="min-w-0 flex-1 p-4 sm:p-6 lg:ml-64 lg:p-10">
        <motion.div
          key={currentPath}
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: -20 }}
          transition={{ duration: 0.3 }}
        >
          <Outlet context={{ openInterviewModalWithResume }} />
        </motion.div>
      </main>

      {/* Uniform interview window. */}
      <UnifiedInterviewModal
        isOpen={interviewModalPreset !== null}
        onClose={() => setInterviewModalPreset(null)}
        onStart={handleInterviewStart}
        defaultMode={interviewModalPreset?.defaultMode || 'text'}
        defaultResumeId={interviewModalPreset?.defaultResumeId}
        hideModeSwitch={interviewModalPreset?.defaultResumeId == null}
        title={interviewModalPreset?.title || 'Start a mock interview'}
        subtitle={interviewModalPreset?.subtitle || 'Select interview patterns and themes, start quickly'}
        startButtonText={interviewModalPreset?.startButtonText || 'Start Interview'}
      />
    </div>
  );
}
