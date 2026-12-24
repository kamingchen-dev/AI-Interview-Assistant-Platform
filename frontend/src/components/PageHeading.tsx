import type { ReactNode } from 'react';

interface PageHeadingProps {
  title: string;
  description: string;
  icon: ReactNode;
  actions?: ReactNode;
}

export default function PageHeading({ title, description, icon, actions }: PageHeadingProps) {
  return (
    <header className="mb-5 flex shrink-0 flex-wrap items-center justify-between gap-x-4 gap-y-3 sm:mb-6">
      <div className="min-w-0">
        <h1 className="flex items-center gap-3 text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
          <span className="shrink-0 text-primary-500" aria-hidden="true">{icon}</span>
          {title}
        </h1>
        <p className="mt-1 text-sm leading-relaxed text-slate-500 dark:text-slate-400">{description}</p>
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </header>
  );
}
