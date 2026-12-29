import { useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import AppShell from '../../../components/AppShell';
import CameraPanel from '../../../components/CameraPanel';
import { useCamera } from '../../../hooks/useCamera';
import api, { errorMessage } from '../../../services/api';

const STEP_MS = 2500;

const INSTRUCTIONS = {
    CENTER: 'Look straight at the camera',
    LEFT: 'Turn your head to your left',
    RIGHT: 'Turn your head to your right',
};

const REASONS = {
    NO_FACE: 'Your face was not clear in every photo. Improve the lighting and keep your whole face in view.',
    SEVERAL_FACES: 'More than one face was in view. Make sure you are alone.',
    WRONG_TURN: 'The head turns did not match the instructions. Turn far enough for one ear to leave the view, and hold it.',
    NOT_MATCHED: 'Your face did not match the one you registered.',
};

const pause = (ms) => new Promise((resolve) => { setTimeout(resolve, ms); });

const FaceVerificationPage = () => {
    const navigate = useNavigate();
    const location = useLocation();
    const { videoRef, active, start, stop, capture } = useCamera();
    const [busy, setBusy] = useState(false);
    // The move on screen now: { step, number, total }. Null before and after the moves.
    const [move, setMove] = useState(null);
    const [error, setError] = useState(location.state?.reason || '');
    const leftPage = useRef(false);

    useEffect(() => {
        leftPage.current = false;
        return () => { leftPage.current = true; };
    }, []);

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
            const { data: challenge } = await api.post('/face/challenge');
            const steps = ['CENTER', ...challenge.steps];
            const form = new FormData();
            for (const [index, step] of steps.entries()) {
                setMove({ step, number: index + 1, total: steps.length });
                await pause(STEP_MS);
                if (leftPage.current) return;
                form.append('frames', await capture(), 'face.jpg');
            }
            setMove(null);
            const { data } = await api.post('/face/verify', form);
            if (leftPage.current) return;
            if (data.verified) {
                stop();
                navigate('/voting');
                return;
            }
            setError(`${REASONS[data.reason]} ${data.attemptsRemaining > 0
                ? `Attempts left: ${data.attemptsRemaining}`
                : 'Verification is locked for a while. Try again later.'}`);
        } catch (err) {
            setError(errorMessage(err));
        }
        setMove(null);
        setBusy(false);
    };

    let status = 'Start the camera to begin';
    if (active) status = 'Place your face inside the oval, then start the check';
    if (busy) status = 'Checking your face...';
    if (move) status = `Step ${move.number} of ${move.total}. ${INSTRUCTIONS[move.step]}`;

    return (
        <AppShell narrow>
            <div className="camera-page">
                <div>
                    <h1>Verify your face</h1>
                    <p className="muted">
                        Follow four short instructions, such as turning your head. This shows that you are really
                        there and not a photo. After this you have 2 minutes to cast your vote.
                    </p>
                </div>
                <CameraPanel videoRef={videoRef} active={active} move={move} />
                <p className={error ? 'message error' : 'camera-status'} role="status">{error || status}</p>
                <div className="btn-row">
                    {active ? (
                        <button onClick={verify} className="btn btn-primary" disabled={busy}>
                            {busy ? 'Checking...' : error ? 'Try again' : 'Start check'}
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
