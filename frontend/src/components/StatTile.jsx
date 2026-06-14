import { useNavigate } from 'react-router-dom';

/**
 * Compact stat tile for the summary row. Label on top, big number, optional
 * delta/subtitle. Minimal — matches Wiz's restrained card style.
 * Pass `to` to make the tile clickable and navigate on click.
 */
export default function StatTile({ label, value, sub, accent, to }) {
  const navigate = useNavigate();

  return (
    <div
      className={`card p-4 ${to ? 'cursor-pointer hover:border-accent/40 hover:bg-ink-850 transition-colors' : ''}`}
      onClick={to ? () => navigate(to) : undefined}
    >
      <div className="label mb-2">{label}</div>
      <div className="text-2xl font-semibold tabular-nums" style={{ color: accent || '#E4E7EC' }}>
        {value}
      </div>
      {sub && <div className="text-2xs text-bone-muted mt-1">{sub}</div>}
    </div>
  );
}