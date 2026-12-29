import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AppShell from '../../../components/AppShell';
import { CandidatePhoto, PartySymbol } from '../../../components/CandidatePhoto';
import InkMark from '../../../components/InkMark';
import { useAuth } from '../../../context/auth';
import api, { errorMessage } from '../../../services/api';
import './DashboardPage.css';

const formatDate = (value) =>
    new Date(value).toLocaleDateString('en-IN', { day: 'numeric', month: 'long', year: 'numeric' });

const DashboardPage = () => {
    const { user } = useAuth();
    const navigate = useNavigate();
    const [status, setStatus] = useState(null);
    const [election, setElection] = useState(null);
    const [candidates, setCandidates] = useState([]);
    const [error, setError] = useState('');

    useEffect(() => {
        const load = async () => {
            const [statusResponse, elections] = await Promise.all([
                api.get('/voter/status'), api.get('/elections/active'),
            ]);
            const active = elections.data[0] ?? null;
            if (active) {
                const { data } = await api.get(`/elections/${active.id}/candidates`);
                setCandidates(data);
            }
            setElection(active);
            setStatus(statusResponse.data);
        };
        load().catch((err) => setError(errorMessage(err)));
    }, []);

    if (!status) {
        return (
            <AppShell>
                {error ? <p className="message error" role="alert">{error}</p> : <p className="muted">Loading...</p>}
            </AppShell>
        );
    }

    const { faceRegistered, hasVoted, constituency } = status;
    const steps = [
        { title: 'Register your face', text: 'Done once, with your camera.', done: faceRegistered },
        { title: 'Verify your face', text: 'Turn your head when asked. It lasts 2 minutes.', done: hasVoted },
        { title: 'Cast your vote', text: 'Your ballot is saved without your name.', done: hasVoted },
    ];
    const current = steps.findIndex((step) => !step.done);

    return (
        <AppShell>
            <div className="voter-layout">
                <section className="panel voter-election">
                    {election ? (
                        <>
                            <div>
                                <div className="voter-title">
                                    <h1>{election.title}</h1>
                                    <span className="tag good">Open for voting</span>
                                </div>
                                {election.description && <p>{election.description}</p>}
                                {election.endDate && <p className="muted">Planned to end on {formatDate(election.endDate)}</p>}
                            </div>
                        </>
                    ) : (
                        <div>
                            <h1>No election is open</h1>
                            <p className="muted">
                                {faceRegistered
                                    ? 'You are ready. Come back when an election starts.'
                                    : 'Register your face now, so you are ready when one starts.'}
                            </p>
                            <p><Link to="/results">See past results</Link></p>
                        </div>
                    )}

                    {hasVoted ? (
                        <div className="voter-done">
                            <InkMark />
                            <div>
                                <h2>You have voted</h2>
                                <p>Results are available after the election ends.</p>
                            </div>
                        </div>
                    ) : (
                        <>
                            <ol className="steps">
                                {steps.map((step, index) => (
                                    <li key={step.title}
                                        className={step.done ? 'done' : index === current ? 'current' : ''}
                                        aria-current={index === current ? 'step' : undefined}
                                    >
                                        <span className="step-number" aria-hidden="true">{step.done ? '✓' : index + 1}</span>
                                        <div>
                                            <h3>{step.title}</h3>
                                            <p className="muted">{step.text}</p>
                                        </div>
                                    </li>
                                ))}
                            </ol>
                            {!faceRegistered && (
                                <button className="btn btn-primary" onClick={() => navigate('/face-register')}>
                                    Register your face
                                </button>
                            )}
                            {faceRegistered && candidates.length > 0 && (
                                <button className="btn btn-primary" onClick={() => navigate('/face-verification')}>
                                    Verify and vote
                                </button>
                            )}
                        </>
                    )}
                </section>

                <aside className="panel voter-details">
                    <h2>Your details</h2>
                    <dl>
                        <div><dt>Name</dt><dd>{user.fullName}</dd></div>
                        <div><dt>Voter ID</dt><dd>{user.voterId}</dd></div>
                        <div><dt>Constituency</dt><dd>{constituency.name}</dd></div>
                        <div><dt>State</dt><dd>{constituency.state}</dd></div>
                        <div>
                            <dt>Face</dt>
                            <dd><span className={`tag ${faceRegistered ? 'good' : 'waiting'}`}>
                                {faceRegistered ? 'Registered' : 'Not registered'}
                            </span></dd>
                        </div>
                        {election && (
                            <div>
                                <dt>Vote</dt>
                                <dd><span className={`tag ${hasVoted ? 'good' : 'waiting'}`}>
                                    {hasVoted ? 'Recorded' : 'Not cast yet'}
                                </span></dd>
                            </div>
                        )}
                    </dl>
                </aside>
            </div>

            {election && (
                <section className="standing">
                    <h2>Candidates in {constituency.name}</h2>
                    {candidates.length === 0 && (
                        <p className="muted">Nobody is standing in your constituency in this election.</p>
                    )}
                    <ul className="standing-list">
                        {candidates.map((candidate) => (
                            <li key={candidate.id}>
                                <CandidatePhoto candidate={candidate} className="standing-photo" />
                                <div>
                                    <h3>{candidate.name}</h3>
                                    <p className="muted">{candidate.party.partyName}</p>
                                    <Link to={`/elections/${election.id}/candidates/${candidate.id}`}>
                                        View profile<span className="visually-hidden"> of {candidate.name}</span>
                                    </Link>
                                </div>
                                <PartySymbol party={candidate.party} />
                            </li>
                        ))}
                    </ul>
                </section>
            )}
        </AppShell>
    );
};

export default DashboardPage;
