/**
 * Wiz-style card with an optional header row (title + action slot).
 */
export default function Card({ title, action, children, className = '', bodyClass = '' }) {
  return (
    <div className={`card ${className}`}>
      {(title || action) && (
        <div className="flex items-center justify-between px-4 h-11 border-b border-ink-700">
          {title && <h3 className="text-xs font-semibold text-bone">{title}</h3>}
          {action}
        </div>
      )}
      <div className={bodyClass}>{children}</div>
    </div>
  );
}
