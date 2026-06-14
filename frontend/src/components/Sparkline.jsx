/**
 * Minimal inline trend line. Wiz-style: thin, no fill by default.
 */
export default function Sparkline({
  data,
  width = 80,
  height = 24,
  color = '#5B8DEF',
  fill = false,
  dot = false,
  accessor = (d) => d.risk,
}) {
  if (!data || data.length === 0) return null;
  const values = data.map(accessor);
  const min = Math.min(...values, 0);
  const max = Math.max(...values, 100);
  const range = max - min || 1;

  const pts = values.map((v, i) => {
    const x = (i / (values.length - 1)) * width;
    const y = height - ((v - min) / range) * (height - 2) - 1;
    return [x, y];
  });

  const linePath = pts.map(([x, y], i) => (i === 0 ? `M ${x} ${y}` : `L ${x} ${y}`)).join(' ');
  const fillPath = `${linePath} L ${width} ${height} L 0 ${height} Z`;
  const last = pts[pts.length - 1];
  const gradId = `sp-${Math.random().toString(36).slice(2, 8)}`;

  return (
    <svg width={width} height={height} viewBox={`0 0 ${width} ${height}`}>
      {fill && (
        <>
          <defs>
            <linearGradient id={gradId} x1="0" x2="0" y1="0" y2="1">
              <stop offset="0%" stopColor={color} stopOpacity="0.25" />
              <stop offset="100%" stopColor={color} stopOpacity="0" />
            </linearGradient>
          </defs>
          <path d={fillPath} fill={`url(#${gradId})`} />
        </>
      )}
      <path d={linePath} stroke={color} strokeWidth="1.5" fill="none" strokeLinecap="round" strokeLinejoin="round" />
      {dot && <circle cx={last[0]} cy={last[1]} r="2" fill={color} />}
    </svg>
  );
}
