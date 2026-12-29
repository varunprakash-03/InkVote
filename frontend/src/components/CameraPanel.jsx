import './CameraPanel.css';

/** Webcam preview with a face guide. Pass the object returned by useCamera. */
const CameraPanel = ({ videoRef, active }) => (
    <div className="camera">
        <video ref={videoRef} muted playsInline hidden={!active} />
        {active ? <div className="camera-guide"></div> : <p>The camera is off</p>}
    </div>
);

export default CameraPanel;
