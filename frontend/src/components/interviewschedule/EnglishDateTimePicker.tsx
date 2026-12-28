import React, { useState, useRef, useEffect, useMemo } from 'react';
import { Calendar as CalendarIcon, ChevronLeft, ChevronRight } from 'lucide-react';
import dayjs from 'dayjs';

interface EnglishDateTimePickerProps {
  value: string;
  onChange: (value: string) => void;
  id?: string;
}

const MONTH_NAMES = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December',
];

const WEEKDAYS = ['Su', 'Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa'];
const HOURS = Array.from({ length: 24 }, (_, i) => String(i).padStart(2, '0'));
const MINUTES = Array.from({ length: 60 }, (_, i) => String(i).padStart(2, '0'));

export const EnglishDateTimePicker: React.FC<EnglishDateTimePickerProps> = ({
  value,
  onChange,
  id,
}) => {
  const parsed = useMemo(() => {
    if (!value) return null;
    const d = dayjs(value);
    return d.isValid() ? d : null;
  }, [value]);

  const [open, setOpen] = useState(false);
  const [viewYear, setViewYear] = useState(() => (parsed ?? dayjs()).year());
  const [viewMonth, setViewMonth] = useState(() => (parsed ?? dayjs()).month());

  const containerRef = useRef<HTMLDivElement>(null);
  const hourListRef = useRef<HTMLDivElement>(null);
  const minuteListRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (parsed) {
      setViewYear(parsed.year());
      setViewMonth(parsed.month());
    }
  }, [parsed]);

  useEffect(() => {
    if (!open) return;

    const handleClickOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
      }
    };

    document.addEventListener('mousedown', handleClickOutside);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  useEffect(() => {
    if (!open) return;
    const activeHour = parsed ? parsed.hour() : dayjs().hour();
    const activeMinute = parsed ? parsed.minute() : dayjs().minute();

    const scrollColumn = (container: HTMLDivElement | null, index: number) => {
      if (!container) return;
      const item = container.children[index] as HTMLElement | undefined;
      if (item) {
        container.scrollTop = Math.max(0, item.offsetTop - container.clientHeight / 2 + item.clientHeight / 2);
      }
    };

    requestAnimationFrame(() => {
      scrollColumn(hourListRef.current, activeHour);
      scrollColumn(minuteListRef.current, activeMinute);
    });
  }, [open, parsed]);

  const calendarCells = useMemo(() => {
    const firstDay = dayjs(new Date(viewYear, viewMonth, 1));
    const startOffset = firstDay.day();
    const startDate = firstDay.subtract(startOffset, 'day');

    return Array.from({ length: 42 }, (_, idx) => {
      const cellDate = startDate.add(idx, 'day');
      return {
        date: cellDate,
        inCurrentMonth: cellDate.month() === viewMonth,
      };
    });
  }, [viewYear, viewMonth]);

  const emitDateTime = (next: dayjs.Dayjs) => {
    onChange(next.format('YYYY-MM-DDTHH:mm'));
  };

  const handleSelectDate = (cellDate: dayjs.Dayjs) => {
    const baseTime = parsed ?? dayjs();
    const updated = cellDate.hour(baseTime.hour()).minute(baseTime.minute()).second(0);
    setViewYear(updated.year());
    setViewMonth(updated.month());
    emitDateTime(updated);
  };

  const handleSelectHour = (hour: number) => {
    const base = parsed ?? dayjs().second(0);
    emitDateTime(base.hour(hour));
  };

  const handleSelectMinute = (minute: number) => {
    const base = parsed ?? dayjs().second(0);
    emitDateTime(base.minute(minute));
  };

  const handlePrevMonth = () => {
    if (viewMonth === 0) {
      setViewYear(y => y - 1);
      setViewMonth(11);
    } else {
      setViewMonth(m => m - 1);
    }
  };

  const handleNextMonth = () => {
    if (viewMonth === 11) {
      setViewYear(y => y + 1);
      setViewMonth(0);
    } else {
      setViewMonth(m => m + 1);
    }
  };

  const handleToday = () => {
    const now = dayjs().second(0);
    setViewYear(now.year());
    setViewMonth(now.month());
    emitDateTime(now);
  };

  const handleClear = () => {
    onChange('');
  };

  const today = dayjs();
  const selectedHour = parsed ? String(parsed.hour()).padStart(2, '0') : null;
  const selectedMinute = parsed ? String(parsed.minute()).padStart(2, '0') : null;

  return (
    <div ref={containerRef} className="relative">
      <button
        id={id}
        type="button"
        aria-haspopup="dialog"
        aria-expanded={open}
        onClick={() => setOpen(prev => !prev)}
        className="w-full px-4 py-3 border border-slate-200 dark:border-slate-700 rounded-xl focus:outline-none focus:ring-2 focus:ring-primary-500 focus:border-primary-500 dark:focus:ring-primary-400 dark:focus:border-primary-400 bg-white dark:bg-slate-800 text-left flex items-center justify-between transition-all"
      >
        <span className={parsed ? 'text-slate-900 dark:text-slate-100' : 'text-slate-400 dark:text-slate-500'}>
          {parsed ? parsed.format('YYYY / MM / DD  HH:mm') : 'YYYY / MM / DD  --:--'}
        </span>
        <CalendarIcon className="w-4 h-4 text-slate-500 dark:text-slate-400 flex-shrink-0" />
      </button>

      {open && (
        <div
          role="dialog"
          aria-label="Choose interview date and time"
          className="absolute left-0 top-full mt-2 z-50 bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-xl shadow-2xl p-3 flex flex-col sm:flex-row gap-3 w-fit max-w-full"
        >
          {/* Calendar Panel */}
          <div className="w-[248px]">
            <div className="flex items-center justify-between mb-2 px-1">
              <span className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                {MONTH_NAMES[viewMonth]} {viewYear}
              </span>
              <div className="flex items-center gap-1">
                <button
                  type="button"
                  onClick={handlePrevMonth}
                  aria-label="Previous month"
                  className="p-1 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-700 text-slate-600 dark:text-slate-300 transition-colors"
                >
                  <ChevronLeft className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={handleNextMonth}
                  aria-label="Next month"
                  className="p-1 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-700 text-slate-600 dark:text-slate-300 transition-colors"
                >
                  <ChevronRight className="w-4 h-4" />
                </button>
              </div>
            </div>

            <div className="grid grid-cols-7 gap-1 mb-1">
              {WEEKDAYS.map(day => (
                <div
                  key={day}
                  className="text-center text-xs font-medium text-slate-500 dark:text-slate-400 py-1"
                >
                  {day}
                </div>
              ))}
            </div>

            <div className="grid grid-cols-7 gap-1">
              {calendarCells.map(({ date: cellDate, inCurrentMonth }) => {
                const isSelected = parsed ? cellDate.isSame(parsed, 'day') : false;
                const isToday = cellDate.isSame(today, 'day');

                return (
                  <button
                    key={cellDate.format('YYYY-MM-DD')}
                    type="button"
                    onClick={() => handleSelectDate(cellDate)}
                    className={`h-8 w-8 mx-auto rounded-lg text-xs font-medium flex items-center justify-center transition-colors ${
                      isSelected
                        ? 'bg-primary-600 text-white font-semibold shadow-sm'
                        : inCurrentMonth
                          ? 'text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-700'
                          : 'text-slate-400 dark:text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-700'
                    } ${isToday && !isSelected ? 'ring-1 ring-primary-500' : ''}`}
                  >
                    {cellDate.date()}
                  </button>
                );
              })}
            </div>

            <div className="flex items-center justify-between pt-2 mt-2 border-t border-slate-200 dark:border-slate-700 px-1">
              <button
                type="button"
                onClick={handleClear}
                className="text-xs font-medium text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 transition-colors"
              >
                Clear
              </button>
              <button
                type="button"
                onClick={handleToday}
                className="text-xs font-medium text-primary-600 dark:text-primary-400 hover:text-primary-700 dark:hover:text-primary-300 transition-colors"
              >
                Today
              </button>
            </div>
          </div>

          {/* Time Panel */}
          <div className="sm:border-l border-t sm:border-t-0 border-slate-200 dark:border-slate-700 pt-2 sm:pt-0 sm:pl-3 flex flex-col">
            <div className="grid grid-cols-2 gap-2 mb-1.5 text-center">
              <span className="text-xs font-medium text-slate-500 dark:text-slate-400">Hour</span>
              <span className="text-xs font-medium text-slate-500 dark:text-slate-400">Min</span>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div
                ref={hourListRef}
                className="h-[212px] w-12 overflow-y-auto space-y-0.5 pr-0.5"
              >
                {HOURS.map(hour => {
                  const isActive = selectedHour === hour;
                  return (
                    <button
                      key={hour}
                      type="button"
                      onClick={() => handleSelectHour(Number(hour))}
                      className={`w-full py-1.5 rounded-lg text-xs font-medium transition-colors ${
                        isActive
                          ? 'bg-primary-600 text-white font-semibold'
                          : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-700'
                      }`}
                    >
                      {hour}
                    </button>
                  );
                })}
              </div>
              <div
                ref={minuteListRef}
                className="h-[212px] w-12 overflow-y-auto space-y-0.5 pr-0.5"
              >
                {MINUTES.map(minute => {
                  const isActive = selectedMinute === minute;
                  return (
                    <button
                      key={minute}
                      type="button"
                      onClick={() => handleSelectMinute(Number(minute))}
                      className={`w-full py-1.5 rounded-lg text-xs font-medium transition-colors ${
                        isActive
                          ? 'bg-primary-600 text-white font-semibold'
                          : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-700'
                      }`}
                    >
                      {minute}
                    </button>
                  );
                })}
              </div>
            </div>
            <div className="pt-2 mt-2 border-t border-slate-200 dark:border-slate-700 flex justify-end">
              <button
                type="button"
                onClick={() => setOpen(false)}
                className="px-3 py-1 rounded-lg bg-primary-600 hover:bg-primary-700 text-white text-xs font-medium transition-colors"
              >
                Done
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
