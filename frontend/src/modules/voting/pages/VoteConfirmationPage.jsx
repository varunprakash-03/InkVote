import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import AppShell from '../../../components/AppShell';
import InkMark from '../../../components/InkMark';
import './VoteConfirmationPage.css';

// Does not show who was chosen: a screen that proves a vote can be used to buy or force one.
const VoteConfirmationPage = () => {
    const navigate = useNavigate();
    const receipt = useLocation().state?.receipt;
    const [copied, setCopied] = useState('');

    const copy = async () => {
        try {
            await navigator.clipboard.writeText(receipt);
            setCopied('Copied');
        } catch {
            setCopied('Copying is blocked. Select the code and copy it, or write it down.');
        }
    };

    return (
        <AppShell>
            <div className="voted">
                <InkMark animated />
                <div>
                    <h1>Your vote is recorded</h1>
                    <p>Your ballot is saved without your name or voter ID, so nobody using this app can see your choice.</p>
                    {receipt && (
                        <section className="voted-receipt">
                            <h2>Your receipt code</h2>
                            <p className="voted-code">{receipt}</p>
                            <p>
                                Save it now. It is not stored, so it cannot be shown again. Use it on
                                the <Link to="/receipt">receipt page</Link> to check that your ballot is counted.
                            </p>
                            <button className="btn btn-quiet" onClick={copy}>Copy code</button>
                            <span role="status">{copied}</span>
                        </section>
                    )}
                    <button onClick={() => navigate('/dashboard')} className="btn btn-primary">Back to dashboard</button>
                </div>
            </div>
        </AppShell>
    );
};

export default VoteConfirmationPage;
