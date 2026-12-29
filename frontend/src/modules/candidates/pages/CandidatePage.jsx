import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import AppShell from '../../../components/AppShell';
import { CandidatePhoto, PartySymbol } from '../../../components/CandidatePhoto';
import api, { errorMessage } from '../../../services/api';
import './CandidatePage.css';

const CandidatePage = () => {
    const { electionId, candidateId } = useParams();
    const [candidate, setCandidate] = useState(null);
    const [error, setError] = useState('');

    useEffect(() => {
        api.get(`/elections/${electionId}/candidates`)
            .then(({ data }) => {
                const found = data.find((c) => String(c.id) === candidateId);
                if (found) setCandidate(found);
                else setError('This candidate is not standing in your constituency.');
            })
            .catch((err) => setError(errorMessage(err)));
    }, [electionId, candidateId]);

    return (
        <AppShell>
            <p className="profile-back"><Link to="/dashboard">Back to all candidates</Link></p>
            {error && <p className="message error" role="alert">{error}</p>}
            {!candidate && !error && <p className="muted">Loading...</p>}

            {candidate && (
                <article className="profile">
                    <aside className="profile-side">
                        <CandidatePhoto candidate={candidate} className="profile-photo" />
                        <PartySymbol party={candidate.party} className="profile-symbol" />
                    </aside>

                    <div className="profile-main">
                        <header>
                            <h1>{candidate.name}</h1>
                            <dl className="profile-facts">
                                <div><dt>Party</dt><dd>{candidate.party.partyName}</dd></div>
                                {candidate.party.leaderName && (
                                    <div><dt>Party leader</dt><dd>{candidate.party.leaderName}</dd></div>
                                )}
                                <div><dt>Standing in</dt><dd>{candidate.constituency.name}, {candidate.constituency.state}</dd></div>
                            </dl>
                        </header>

                        <section>
                            <h2>Manifesto</h2>
                            <p className="profile-text">{candidate.manifesto || 'No manifesto has been added.'}</p>
                        </section>

                        <section>
                            <h2>Past terms</h2>
                            {candidate.terms.length === 0 && <p>No earlier terms are listed.</p>}
                            <ol className="terms">
                                {candidate.terms.map((term) => (
                                    <li key={`${term.office}-${term.startYear}`}>
                                        <span className="term-years">
                                            {term.startYear} to {term.endYear ?? 'now'}
                                        </span>
                                        <div>
                                            <h3>{term.office}</h3>
                                            {term.workDone && <p className="profile-text">{term.workDone}</p>}
                                        </div>
                                    </li>
                                ))}
                            </ol>
                        </section>

                        {candidate.biography && (
                            <section>
                                <h2>About</h2>
                                <p className="profile-text">{candidate.biography}</p>
                            </section>
                        )}
                        <p className="muted">These details were entered by the election admin.</p>
                    </div>
                </article>
            )}
        </AppShell>
    );
};

export default CandidatePage;
