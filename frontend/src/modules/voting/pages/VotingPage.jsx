import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import AppShell from '../../../components/AppShell';
import { CandidatePhoto, PartySymbol } from '../../../components/CandidatePhoto';
import api, { errorMessage } from '../../../services/api';
import './VotingPage.css';

const VotingPage = () => {
    const navigate = useNavigate();
    const dialogRef = useRef(null);
    const [election, setElection] = useState(null);
    const [candidates, setCandidates] = useState([]);
    const [selectedCandidate, setSelectedCandidate] = useState(null);
    const [loading, setLoading] = useState(true);
    const [submitting, setSubmitting] = useState(false);
    const [error, setError] = useState('');

    useEffect(() => {
        const load = async () => {
            try {
                const { data: elections } = await api.get('/elections/active');
                if (elections.length > 0) {
                    const { data } = await api.get(`/elections/${elections[0].id}/candidates`);
                    setElection(elections[0]);
                    setCandidates(data);
                }
            } catch (err) {
                setError(errorMessage(err));
            } finally {
                setLoading(false);
            }
        };
        load();
    }, []);

    const handleSelectCandidate = (candidate) => {
        setSelectedCandidate(candidate);
        dialogRef.current.showModal();
    };

    const handleConfirmVote = async () => {
        setSubmitting(true);
        try {
            const { data } = await api.post(`/elections/${election.id}/votes`, { candidateId: selectedCandidate.id });
            navigate('/vote-confirmation', { replace: true, state: { receipt: data.receipt } });
        } catch (err) {
            if (err.response?.status === 403) {
                navigate('/face-verification', { replace: true, state: { reason: errorMessage(err) } });
                return;
            }
            setError(errorMessage(err));
            setSubmitting(false);
            dialogRef.current.close();
        }
    };

    return (
        <AppShell narrow>
            <div className="ballot-intro">
                <h1>{election ? election.title : 'Cast your vote'}</h1>
                {election && <p className="muted">Choose one candidate. You confirm on the next step.</p>}
            </div>

            {error && <p className="message error" role="alert">{error}</p>}
            {loading && <p className="muted">Loading candidates...</p>}
            {!loading && !error && candidates.length === 0 && (
                <p className="panel">There is nobody to vote for in your constituency right now.</p>
            )}

            {candidates.length > 0 && (
                <ol className="ballot">
                    {candidates.map((candidate, index) => (
                        <li key={candidate.id}>
                            <span className="ballot-number" aria-hidden="true">{index + 1}</span>
                            <CandidatePhoto candidate={candidate} />
                            <div className="ballot-candidate">
                                <h2>{candidate.name}</h2>
                                <p>{candidate.party.partyName}</p>
                            </div>
                            <PartySymbol party={candidate.party} className="ballot-symbol" />
                            <button
                                className="btn btn-primary"
                                onClick={() => handleSelectCandidate(candidate)}
                                aria-label={`Vote for ${candidate.name}`}
                            >
                                Vote
                            </button>
                        </li>
                    ))}
                </ol>
            )}

            <dialog
                ref={dialogRef}
                className="ballot-dialog"
                aria-labelledby="ballot-dialog-title"
                onCancel={(e) => submitting && e.preventDefault()}
            >
                <h2 id="ballot-dialog-title">Confirm your vote</h2>
                {selectedCandidate && (
                    <div className="ballot-choice">
                        <CandidatePhoto candidate={selectedCandidate} />
                        <div>
                            <strong>{selectedCandidate.name}</strong>
                            <p>{selectedCandidate.party.partyName}</p>
                        </div>
                        <PartySymbol party={selectedCandidate.party} />
                    </div>
                )}
                <p>You cannot change your vote after this.</p>
                <div className="btn-row">
                    <button className="btn btn-primary" onClick={handleConfirmVote} disabled={submitting}>
                        {submitting ? 'Casting vote...' : 'Cast vote'}
                    </button>
                    <button className="btn btn-quiet" onClick={() => dialogRef.current.close()} disabled={submitting}>
                        Go back
                    </button>
                </div>
            </dialog>
        </AppShell>
    );
};

export default VotingPage;
