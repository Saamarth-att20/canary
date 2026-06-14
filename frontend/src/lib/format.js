// Backend uses 3 bands (CALM/WATCH/ALARM). The Wiz-style UI presents them with
// severity vocabulary + colors. Mapping kept in one place.

export function bandColor(band) {
  switch (band) {
    case 'ALARM': return '#F0436E';  // critical/red
    case 'WATCH': return '#F5C04E';  // medium/yellow
    case 'CALM':  return '#4FB286';  // low/green
    default:      return '#646E80';
  }
}

// Severity label shown in the UI for each band.
export function bandLabel(band) {
  switch (band) {
    case 'ALARM': return 'Critical';
    case 'WATCH': return 'Medium';
    case 'CALM':  return 'Low';
    default:      return 'Unknown';
  }
}

// Tailwind classes for a severity pill background + text.
export function pillClass(band) {
  switch (band) {
    case 'ALARM': return 'bg-sev-critical/15 text-sev-critical';
    case 'WATCH': return 'bg-sev-medium/15 text-sev-medium';
    case 'CALM':  return 'bg-sev-low/15 text-sev-low';
    default:      return 'bg-ink-800 text-bone-muted';
  }
}

export function relativeTime(iso) {
  const d = new Date(iso);
  const diff = Date.now() - d.getTime();
  const m = Math.floor(diff / 60000);
  if (m < 1) return 'just now';
  if (m < 60) return `${m}m ago`;
  const h = Math.floor(m / 60);
  if (h < 24) return `${h}h ago`;
  const days = Math.floor(h / 24);
  return `${days}d ago`;
}

export function absTime(iso) {
  const d = new Date(iso);
  return d.toLocaleString('en-US', {
    month: 'short', day: 'numeric',
    hour: 'numeric', minute: '2-digit',
  });
}

export function pad(n, len = 2) {
  return String(n).padStart(len, '0');
}

export function formatScore(n) {
  return String(Math.round(n));
}
