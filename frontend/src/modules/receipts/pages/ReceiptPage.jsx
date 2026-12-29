import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../../context/auth';
import api, { errorMessage } from '../../../services/api';
import AuthLayout from '../../auth/pages/AuthLayout';

const OUTCOMES = {
    COUNTED: { tone: '', title: 'Your ballot is counted', text: 'It has not changed since you cast it.' },
    CHANGED: { tone: 'error', title: 'This ballot was changed', text: 'It no longer matches the vote that was cast. Tell the election admin.' },
    NOT_FOUND: { tone: 'error', title: 'No ballot has this code', text: 'Check the code for typing mistakes. If it is right, tell the election admin.' },
};

/** Works without logging in, so a voter does not have to say who they are. */
const ReceiptPage = () => {
    const { isAuthenticated } = useAuth();
    const [code, setCode] = useState('');
    const [result, setResult] = useState(null);
    const [error, setError] = useState('');
    const [loading, setLoading] = useState(false);

    const check = async (e) => {
        e.preventDefault();
        setLoading(true);
        setError('');
        setResult(null);
        try {
            const { data } = await api.post('/public/receipts/check', { code });
            setResult(data);
        } catch (err) {
            setError(errorMessage(err));
        } finally {
            setLoading(false);
        }
    };

    const outcome = result && OUTCOMES[result.status];

    return (
        <AuthLayout title="Check your vote receipt" intro="See that your ballot is in the count. It never shows who you voted for.">
            <form className="form" onSubmit={check}>
                {error && <p className="message error" role="alert">{error}</p>}
                <label className="field">
                    Receipt code
                    <input value={code} onChange={(e) => { setCode(e.target.value); setResult(null); }}
                        placeholder="XXXX-XXXX-XXXX-XXXX-XXXX" autoComplete="off" autoCapitalize="characters"
                        spellCheck={false} maxLength={60} required />
                    <small>You got this code right after you voted.</small>
                </label>
                <button className="btn btn-primary" disabled={loading}>{loading ? 'Checking...' : 'Check receipt'}</button>
                <div role="status">
                    {outcome && (
                        <div className={`message ${outcome.tone}`}>
                            <strong>{outcome.title}</strong>
                            {result.electionTitle && <p>{result.electionTitle}</p>}
                            <p>{outcome.text}</p>
                        </div>
                    )}
                </div>
            </form>
            <p><Link to={isAuthenticated ? '/dashboard' : '/'}>{isAuthenticated ? 'Back to dashboard' : 'Back to log in'}</Link></p>
        </AuthLayout>
    );
};

export default ReceiptPage;
