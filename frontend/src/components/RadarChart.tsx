import {useMemo} from 'react';
import {
    PolarAngleAxis,
    PolarGrid,
    PolarRadiusAxis,
    Radar,
    RadarChart as RechartsRadarChart,
    ResponsiveContainer,
    Tooltip
} from 'recharts';
import {normalizeScore} from '../utils/score';

interface RadarChartProps {
  data: Array<{
    subject: string;
    score: number;
    fullMark: number;
  }>;
  height?: number;
  className?: string;
}

/**
 * Radar Chart Component (Auto-Resolidated to Uniform Scale)
 */
export default function RadarChart({ data, height = 320, className = '' }: RadarChartProps) {
  // Normalize data: downscale all dimensions to the maximum full fraction
  const normalizedData = useMemo(() => {
    if (!data || data.length === 0) return [];

    const maxFullMark = Math.max(...data.map(item => item.fullMark));

    // Calculate all fractions after uniformation and find maximum value (possibly exceeding maxFullmark)
      const normalizedScores = data.map(item =>
      normalizeScore(item.score, item.fullMark, maxFullMark)
    );
    const maxNormalizedScore = Math.max(...normalizedScores, maxFullMark);

    // Use actual maximum value as domain, but at least maxFullmark
    const chartMax = Math.max(maxFullMark, maxNormalizedScore);

    return data.map(item => ({
      subject: item.subject,
      score: normalizeScore(item.score, item.fullMark, maxFullMark),
      fullMark: chartMax,
      originalScore: item.score,
      originalFullMark: item.fullMark
    }));
  }, [data]);

    // Check for dark color mode
    const isDark = typeof window !== 'undefined' && document.documentElement.classList.contains('dark');

    const gridColor = isDark ? '#334155' : '#e2e8f0';
    const tickColor = isDark ? '#94a3b8' : '#64748b';
    const tooltipBg = isDark ? '#1e293b' : '#fff';
    const tooltipBorder = isDark ? '#334155' : '#e2e8f0';

  return (
    <div className={className} style={{ height }}>
      <ResponsiveContainer width="100%" height="100%">
        <RechartsRadarChart data={normalizedData}>
            <PolarGrid stroke={gridColor}/>
          <PolarAngleAxis
            dataKey="subject"
            tick={{fill: tickColor, fontSize: 12, fontWeight: 500}}
          />
          <PolarRadiusAxis
            angle={90}
            domain={[0, normalizedData.length > 0 ? normalizedData[0].fullMark : 40]}
            tick={{fill: tickColor, fontSize: 10}}
            tickFormatter={(value) => value.toString()}
          />
          <Radar
            name="Score"
            dataKey="score"
            stroke="#6366f1"
            fill="#6366f1"
            fillOpacity={0.6}
            strokeWidth={2}
          />
          <Tooltip
            contentStyle={{
                backgroundColor: tooltipBg,
                border: `1px solid ${tooltipBorder}`,
              borderRadius: '12px',
              boxShadow: '0 4px 12px rgba(0,0,0,0.1)'
            }}
            formatter={(_value: number | undefined, _name: string | undefined, props: any) => {
              const originalScore = props?.payload?.originalScore ?? 0;
              const originalFullMark = props?.payload?.originalFullMark ?? 40;
                const percentage = originalFullMark > 0
                    ? Math.round((originalScore / originalFullMark) * 100)
                : 0;
              return [`${originalScore}/${originalFullMark} (${percentage}%)`, 'Score'];
            }}
          />
        </RechartsRadarChart>
      </ResponsiveContainer>
    </div>
  );
}
