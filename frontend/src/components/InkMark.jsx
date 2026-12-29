import './InkMark.css';

/** A finger with the violet ink mark given to people who have voted. */
const InkMark = ({ className = '', animated = false }) => (
    <svg className={`ink-mark ${animated ? 'animated' : ''} ${className}`} viewBox="0 0 120 190" aria-hidden="true">
        <path className="ink-mark-line" d="M20 190V64C20 28 38 8 60 8s40 20 40 56v126" />
        <path className="ink-mark-line" d="M38 62c0-22 9-34 22-34s22 12 22 34v14c0 10-8 15-22 15s-22-5-22-15z" />
        <path className="ink-mark-line" d="M40 158c12 4 28 4 40 0M44 169c10 3 22 3 32 0" />
        <path className="ink-mark-ink" pathLength="1" d="M59 58c2 22-1 44 1 72" />
    </svg>
);

export default InkMark;
