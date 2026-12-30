import './CameraPanel.css';

/** Shown on the mirrored preview, so an arrow to the left means the person's own left. */
const Arrow = ({ to }) => (
    <svg className={`camera-arrow ${to === 'LEFT' ? 'left' : 'right'}`} viewBox="0 0 60 60" aria-hidden="true">
        <path d="M8 30h42M32 12l18 18-18 18" />
    </svg>
);

/** Webcam preview with a face guide. Pass the object returned by useCamera, and the head turn to show, if any. */
const CameraPanel = ({ videoRef, active, move }) => (
    <div className="camera">
        <video ref={videoRef} muted playsInline hidden={!active} />
        {active ? <div className="camera-guide"></div> : <p>The camera is off</p>}
        {move && move.step !== 'CENTER' && <Arrow to={move.step} />}
        {move && (
            <ol className="camera-progress" aria-hidden="true">
                {Array.from({ length: move.total }, (_, index) => (
                    <li key={index} className={index < move.number ? 'done' : ''}></li>
                ))}
            </ol>
        )}
    </div>
);

export default CameraPanel;
