import { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import AppShell from '../../../components/AppShell';
import CameraPanel from '../../../components/CameraPanel';
import { useCamera } from '../../../hooks/useCamera';
import api, { errorMessage } from '../../../services/api';

const FaceVerificationPage = () => {
    const navigate = useNavigate();
    const location = useLocation();
    const { videoRef, active, start, stop, capture } = useCamera();
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState(location.state?.reason || '');

    const startCamera = async () => {
        setError('');
        try {
            await start();
        } catch {
            setError('Unable to access the camera. Allow camera access in your browser.');
        }
    };

    const verify = async () => {
        setBusy(true);
        setError('');
        try {
            const { data } = await api.post('/face/verify', await capture());
            if (data.verified) {
                stop();
                navigate('/voting');
                return;
            }
            setError(data.attemptsRemaining > 0
                ? `Your face did not match. Attempts left: ${data.attemptsRemaining}`
                : 'Your face did not match. Verification is locked for a while. Try again later.');
        } catch (err) {
            setError(errorMessage(err));
        }
        setBusy(false);
    };

    return (
        <AppShell narrow>
            <div className="camera-page">
                <div>
                    <h1>Verify your face</h1>
                    <p className="muted">After this you have 2 minutes to cast your vote.</p>
                </div>
                <CameraPanel videoRef={videoRef} active={active} />
                <p className={error ? 'message error' : ''} role="status">
                    {error || (active ? 'Place your face inside the oval' : 'Start the camera to begin')}
                </p>
                <div className="btn-row">
                    {active ? (
                        <button onClick={verify} className="btn btn-primary" disabled={busy}>
                            {busy ? 'Verifying...' : 'Verify face'}
                        </button>
                    ) : (
                        <button onClick={startCamera} className="btn btn-primary">Start camera</button>
                    )}
                    <button onClick={() => navigate('/dashboard')} className="btn btn-quiet" disabled={busy}>
                        Cancel
                    </button>
                </div>
            </div>
        </AppShell>
    );
};

export default FaceVerificationPage;
