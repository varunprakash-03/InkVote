import { useNavigate } from 'react-router-dom';
import AppShell from '../../../components/AppShell';
import InkMark from '../../../components/InkMark';
import './VoteConfirmationPage.css';

// Does not show who was chosen: a screen that proves a vote can be used to buy or force one.
const VoteConfirmationPage = () => {
    const navigate = useNavigate();

    return (
        <AppShell>
            <div className="voted">
                <InkMark animated />
                <div>
                    <h1>Your vote is recorded</h1>
                    <p>Your ballot is saved without your name or voter ID, so nobody using this app can see your choice.</p>
                    <p className="muted">Results are available after the election ends.</p>
                    <button onClick={() => navigate('/dashboard')} className="btn btn-primary">Back to dashboard</button>
                </div>
            </div>
        </AppShell>
    );
};

export default VoteConfirmationPage;
