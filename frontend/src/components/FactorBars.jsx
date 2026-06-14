import { bandColor } from '../lib/format.js';

/**
 * Factor breakdown — horizontal bars, Wiz-flat style (no animation, thin bars).
 */
export default function FactorBars({ factors }) {
  const maxContribution = Math.max(...factors.map((f) => f.contribution), 1);

  return (
    <div className="divide-y divide-ink-700/50">
      {factors.map((factor, i) => {
        const widthPct = (factor.contribution / maxContribution) * 100;
        const color =
          factor.value >= 70 ? '#F0436E' : factor.value >= 40 ? '#F5C04E' : '#4FB286';
        return (
          <div key={factor.id} className="px-4 py-3">
            <div className="flex items-center justify-between mb-1.5">
              <div className="flex items-center gap-2.5">
                <span className="font-mono text-2xs text-bone-muted tabular-nums w-4">{i + 1}</span>
                <span className="text-xs text-bone">{factor.name}</span>
              </div>
              <div className="flex items-center gap-3 font-mono text-2xs text-bone-muted">
                <span>w {factor.weight.toFixed(2)}</span>
                <span className="text-bone-dim">σ {factor.zScore >= 0 ? '+' : ''}{factor.zScore}</span>
                <span className="text-bone tabular-nums w-7 text-right">{factor.value}</span>
              </div>
            </div>
            <div className="h-1.5 bg-ink-800 rounded-full overflow-hidden">
              <div className="h-full rounded-full" style={{ width: `${widthPct}%`, background: color }} />
            </div>
          </div>
        );
      })}
    </div>
  );
}
