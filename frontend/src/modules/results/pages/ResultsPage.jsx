import { useEffect, useState } from 'react';
import AppShell from '../../../components/AppShell';
import { CandidatePhoto } from '../../../components/CandidatePhoto';
import ConstituencyPicker from '../../../components/ConstituencyPicker';
import api, { errorMessage } from '../../../services/api';
import './ResultsPage.css';

const votes = (count) => `${count} ${count === 1 ? 'vote' : 'votes'}`;

/** The candidate with the most votes. Null when nobody voted or the top two are level. */
const winnerOf = (place) => {
    const [first, second] = place.candidates;
    return first.votes > 0 && first.votes !== second?.votes ? first : null;
};

const outcomeOf = (place) => {
    if (place.totalVotes === 0) return 'No votes cast';
    return winnerOf(place) ? null : 'Tie';
};

const turnoutOf = (place) => (place.votersOnList ? (place.totalVotes / place.votersOnList) * 100 : null);

const ResultsPage = () => {
    const [elections, setElections] = useState(null);
    const [electionId, setElectionId] = useState(null);
    const [homeId, setHomeId] = useState(null);
    const [results, setResults] = useState(null);
    const [placeId, setPlaceId] = useState('');
    const [error, setError] = useState('');

    useEffect(() => {
        Promise.all([api.get('/elections/completed'), api.get('/voter/status')])
            .then(([list, status]) => {
                setHomeId(status.data.constituency.id);
                setElections(list.data);
                setElectionId(list.data[0]?.id ?? null);
            })
            .catch((err) => setError(errorMessage(err)));
    }, []);

    useEffect(() => {
        if (!electionId) return undefined;
        let current = true;
        api.get(`/elections/${electionId}/results`)
            .then(({ data }) => {
                if (!current) return;
                const home = data.constituencies.find((place) => place.constituencyId === homeId);
                setPlaceId((home ?? data.constituencies[0]).constituencyId);
                setResults(data);
            })
            .catch((err) => current && setError(errorMessage(err)));
        return () => { current = false; };
    }, [electionId, homeId]);

    const places = results?.constituencies ?? [];
    const place = places.find((item) => String(item.constituencyId) === String(placeId));
    const seats = places.reduce((all, item) => {
        const party = winnerOf(item)?.partyName;
        return party ? { ...all, [party]: (all[party] ?? 0) + 1 } : all;
    }, {});
    const ranking = Object.entries(seats).sort((a, b) => b[1] - a[1]);
    const turnout = place && turnoutOf(place);

    return (
        <AppShell>
            <div className="results-head">
                <h1>Election results</h1>
                {elections?.length > 1 && (
                    <label className="field">
                        Election
                        <select value={electionId} onChange={(e) => { setResults(null); setElectionId(Number(e.target.value)); }}>
                            {elections.map((item) => <option key={item.id} value={item.id}>{item.title}</option>)}
                        </select>
                    </label>
                )}
            </div>

            {error && <p className="message error" role="alert">{error}</p>}
            {!error && (!elections || (electionId && !results)) && <p className="muted">Loading...</p>}
            {elections?.length === 0 && (
                <div className="panel">
                    <h2>No results yet</h2>
                    <p className="muted">Results appear here as soon as an election ends.</p>
                </div>
            )}

            {results && (
                <>
                    <section className="results-summary">
                        <h2>{results.title}</h2>
                        <p>{votes(results.totalVotes)} in {places.length} {places.length === 1 ? 'constituency' : 'constituencies'}</p>
                        {ranking.length > 0 && (
                            <ul className="results-seats" aria-label="Constituencies won by each party">
                                {ranking.map(([party, count]) => (
                                    <li key={party}>
                                        <span>{party}</span>
                                        <span className="results-seat-row" aria-hidden="true">
                                            {Array.from({ length: Math.min(count, 40) }, (_, i) => <i key={i}></i>)}
                                        </span>
                                        <strong>{count} won</strong>
                                    </li>
                                ))}
                            </ul>
                        )}
                    </section>

                    <div className="results-layout">
                        <section className="panel results-place">
                            <div className="results-picker">
                                <ConstituencyPicker key={results.electionId} value={placeId} onChange={setPlaceId}
                                    places={places.map((item) => ({ id: item.constituencyId, state: item.state, name: item.name }))} />
                            </div>
                            {place ? (
                                <>
                                    <div>
                                        <h2>{place.name}{place.constituencyId === homeId && ', your constituency'}</h2>
                                        <p className="muted">
                                            {turnout === null
                                                ? votes(place.totalVotes)
                                                : `${place.totalVotes} of ${place.votersOnList} people on the voter list voted, a turnout of ${turnout.toFixed(1)}%`}
                                        </p>
                                        {outcomeOf(place) && <p className="message waiting">{outcomeOf(place)}</p>}
                                    </div>
                                    <ol className="results-candidates">
                                        {place.candidates.map((candidate) => {
                                            const share = place.totalVotes ? (candidate.votes / place.totalVotes) * 100 : 0;
                                            return (
                                                <li key={candidate.candidateId}>
                                                    <CandidatePhoto candidate={candidate} />
                                                    <div>
                                                        <h3>
                                                            {candidate.name}
                                                            {candidate === winnerOf(place) && <span className="tag good">Won</span>}
                                                        </h3>
                                                        <p className="muted">{candidate.partyName}</p>
                                                        <span className="results-bar" aria-hidden="true">
                                                            <span style={{ width: `${share}%` }}></span>
                                                        </span>
                                                    </div>
                                                    <p className="results-votes">
                                                        <strong>{share.toFixed(1)}%</strong>
                                                        {votes(candidate.votes)}
                                                    </p>
                                                </li>
                                            );
                                        })}
                                    </ol>
                                </>
                            ) : <p className="muted">Choose a constituency to see its result.</p>}
                        </section>

                        <section>
                            <h2>All constituencies</h2>
                            <ul className="results-all">
                                {places.map((item) => (
                                    <li key={item.constituencyId}>
                                        <button aria-current={item === place || undefined} onClick={() => setPlaceId(item.constituencyId)}>
                                            <strong>{item.name}</strong>
                                            <span>{outcomeOf(item) ?? `${winnerOf(item).name}, ${winnerOf(item).partyName}`}</span>
                                        </button>
                                    </li>
                                ))}
                            </ul>
                        </section>
                    </div>
                </>
            )}
        </AppShell>
    );
};

export default ResultsPage;
