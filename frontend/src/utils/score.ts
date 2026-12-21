/**
 * Fractional calculation and reclassification tool functions
 */

/**
 * Calculated percentage
 * @param score Current Score
 * @param maxScore Full score.
 * @returns Percentage (0-100)
 */
export function calculatePercentage(score: number, maxScore: number): number {
  if (maxScore === 0) return 0;
  return Math.round((score / maxScore) * 100);
}

/**
 * Normalize score to the specified full score
 * @param score Original fraction
 * @param originalMax Original Full Score
 * @param targetMax Target score.
 * @returns Scores after regularization
 */
export function normalizeScore(
  score: number,
  originalMax: number,
  targetMax: number
): number {
  if (originalMax === 0) return 0;
  return (score / originalMax) * targetMax;
}

/**
 * Check for dark color mode
 */
function isDarkMode(): boolean {
  return typeof window !== 'undefined' && document.documentElement.classList.contains('dark');
}

/**
 * Get colour class names based on fractions
 * @param score Scores
 * @param thresholds Threshold configuration, default [85, 70]
 * @returns Tailwind CSS Colour Class Name
 */
export function getScoreColor(
  score: number,
  thresholds: [number, number] = [80, 70]
): string {
  const dark = isDarkMode();

  if (dark) {
    // Darker mode: use softer colors
    if (score >= thresholds[0]) return 'bg-emerald-500/20 text-emerald-400';
    if (score >= thresholds[1]) return 'bg-yellow-500/20 text-yellow-400';
    return 'bg-red-500/20 text-red-400';
  }

  // Light Mode
  if (score >= thresholds[0]) return 'bg-emerald-100 text-emerald-600';
  if (score >= thresholds[1]) return 'bg-amber-100 text-amber-600';
  return 'bg-red-100 text-red-600';
}

/**
 * Get progress bar colour class names by fraction (for progress bar)
 */
export function getScoreProgressColor(
  score: number,
  thresholds: [number, number] = [80, 70]
): string {
  if (score >= thresholds[0]) return 'bg-emerald-500';
  if (score >= thresholds[1]) return 'bg-amber-500';
  return 'bg-red-500';
}

/**
 * Fetch text colour class names based on fractions
 */
export function getScoreTextColor(
  score: number,
  thresholds: [number, number] = [80, 70]
): string {
  if (score >= thresholds[0]) return 'text-emerald-500';
  if (score >= thresholds[1]) return 'text-amber-500';
  return 'text-red-500';
}
