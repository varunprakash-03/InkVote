import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import AppShell from '../../../components/AppShell';
import CameraPanel from '../../../components/CameraPanel';
import { useCamera } from '../../../hooks/useCamera';
import api, { errorMessage } from '../../../services/api';

const FaceRegisterPage = () => {
    const navigate = useNavigate();
    const { videoRef, active, start, stop, capture } = useCamera();
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const [message, setMessage] = useState('Start the camera to register your face');

    const startCamera = async () => {
        setError('');
        try {
            await start();
            setMessage('Place your face inside the oval');
        } catch {
            setError('Unable to access the camera. Allow camera access in your browser.');
        }
    };

    const register = async () => {
        setBusy(true);
        setError('');
        setMessage('Registering your face...');
        try {
            const form = new FormData();
            form.append('image', await capture(), 'face.jpg');
            await api.post('/face/register', form);
            stop();
            navigate('/dashboard');
        } catch (err) {
            setError(errorMessage(err));
            setBusy(false);
        }
    };

    return (
        <AppShell narrow>
            <div className="camera-page">
                <div>
                    <h1>Register your face</h1>
                    <p className="muted">You do this once. Your photo is turned into numbers and is not stored.</p>
                </div>
                <CameraPanel videoRef={videoRef} active={active} />
                <p className={error ? 'message error' : ''} role="status">{error || message}</p>
                <div className="btn-row">
                    {active ? (
                        <button onClick={register} className="btn btn-primary" disabled={busy}>
                            {busy ? 'Registering...' : 'Register face'}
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

export default FaceRegisterPage;
