import { useCallback, useEffect, useState } from 'react';
import AppShell from '../../../components/AppShell';
import { CandidatePhoto, PartySymbol } from '../../../components/CandidatePhoto';
import api, { errorMessage } from '../../../services/api';
import CandidateForm from '../components/CandidateForm';
import Field from '../components/Field';
import PartyForm from '../components/PartyForm';
import './AdminDashboard.css';

const EMPTY_ELECTION = { title: '', description: '', startDate: '', endDate: '' };

// Leaves out blank optional fields: the backend would reject '' as a date.
const filled = (form) => Object.fromEntries(Object.entries(form).filter(([, value]) => value !== ''));

const STATUS = {
    UPCOMING: { label: 'Not started', tone: 'waiting' },
    ACTIVE: { label: 'Active', tone: 'good' },
    COMPLETED: { label: 'Ended', tone: '' },
};

const StatusTag = ({ status }) => <span className={`tag ${STATUS[status].tone}`}>{STATUS[status].label}</span>;

const AdminDashboard = () => {
    const [stats, setStats] = useState(null);
    const [elections, setElections] = useState([]);
    const [detail, setDetail] = useState(null);
    const [results, setResults] = useState(null);
    const [audit, setAudit] = useState(null);
    const [notice, setNotice] = useState(null);
    const [busy, setBusy] = useState(false);
    const [creating, setCreating] = useState(false);

    const [newElection, setNewElection] = useState(EMPTY_ELECTION);
    const [constituencies, setConstituencies] = useState([]);
    const [newPlace, setNewPlace] = useState({ state: '', name: '' });
    // The party or candidate form that is open: { type, item }. No item means a new one.
    const [editing, setEditing] = useState(null);

    const loadOverview = useCallback(async () => {
        const [statsResponse, electionsResponse, constituenciesResponse] = await Promise.all([
            api.get('/admin/stats'), api.get('/admin/elections'), api.get('/public/constituencies'),
        ]);
        setStats(statsResponse.data);
        setElections(electionsResponse.data);
        setConstituencies(constituenciesResponse.data);
    }, []);

    const loadElection = async (id) => {
        const { data } = await api.get(`/admin/elections/${id}`);
        const finished = data.election.status === 'COMPLETED';
        const resultsResponse = finished ? await api.get(`/admin/elections/${id}/results`) : null;
        setDetail(data);
        setResults(resultsResponse?.data ?? null);
        setAudit(null);
        setEditing(null);
    };

    useEffect(() => {
        loadOverview().catch((err) => setNotice({ error: true, text: errorMessage(err) }));
    }, [loadOverview]);

    /** Runs one action, then shows its outcome. */
    const run = async (action, success) => {
        setBusy(true);
        setNotice(null);
        try {
            await action();
            if (success) setNotice({ text: success });
        } catch (err) {
            setNotice({ error: true, text: errorMessage(err) });
        } finally {
            setBusy(false);
        }
    };

    const election = detail?.election;

    const createElection = (e) => {
        e.preventDefault();
        run(async () => {
            const { data } = await api.post('/admin/elections', filled(newElection));
            setNewElection(EMPTY_ELECTION);
            setCreating(false);
            await Promise.all([loadOverview(), loadElection(data.id)]);
        }, 'Election created. Add parties and candidates, then start it.');
    };

    const addConstituency = (e) => {
        e.preventDefault();
        run(async () => {
            await api.post('/admin/constituencies', newPlace);
            setNewPlace({ ...newPlace, name: '' });
            const { data } = await api.get('/public/constituencies');
            setConstituencies(data);
        }, 'Constituency added');
    };

    /** Saves the open form as a new item, or over the item being edited. */
    const saveItem = (collection, success) => (body) => run(async () => {
        const path = `/admin/elections/${election.id}/${collection}`;
        await (editing.item ? api.put(`${path}/${editing.item.id}`, body) : api.post(path, body));
        await loadElection(election.id);
    }, success);

    const removeCandidate = (candidate) => {
        if (!window.confirm(`Remove ${candidate.name} from this election?`)) return;
        run(async () => {
            await api.delete(`/admin/elections/${election.id}/candidates/${candidate.id}`);
            await loadElection(election.id);
        }, 'Candidate removed');
    };

    const states = [...new Set(constituencies.map((place) => place.state))];
    const upcoming = election?.status === 'UPCOMING';
    const places = (detail?.candidates ?? []).map((c) => `${c.constituency.name} (${c.constituency.state})`);
    const shortPlaces = [...new Set(places)].filter((name) => places.filter((other) => other === name).length < 2);
    const ready = places.length > 0 && shortPlaces.length === 0;

    const changeStatus = (action, question, success) => {
        if (!window.confirm(question)) return;
        run(async () => {
            await api.post(`/admin/elections/${election.id}/${action}`);
            await Promise.all([loadOverview(), loadElection(election.id)]);
        }, success);
    };

    const checkBallots = () => run(async () => {
        const { data } = await api.get(`/admin/elections/${election.id}/audit`);
        setAudit(data);
    });

    const openElection = (id) => run(async () => {
        await loadElection(id);
        setCreating(false);
    });

    return (
        <AppShell>
            <div className="admin-title">
                <h1>Elections</h1>
                {stats && (
                    <dl className="admin-stats">
                        <div><dt>On voter list</dt><dd>{stats.votersOnList}</dd></div>
                        <div><dt>Registered voters</dt><dd>{stats.totalVoters}</dd></div>
                        <div><dt>Faces registered</dt><dd>{stats.faceRegisteredVoters}</dd></div>
                        <div><dt>Votes in active election</dt><dd>{stats.activeElectionBallots}</dd></div>
                    </dl>
                )}
            </div>

            {notice && (
                <p className={`message admin-notice ${notice.error ? 'error' : ''}`} role="status">{notice.text}</p>
            )}

            <div className="admin-layout">
                <div className="admin-nav">
                    <button className="btn btn-primary" onClick={() => setCreating(true)}>New election</button>
                    <ul>
                        {elections.map((item) => {
                            const current = !creating && item.id === election?.id;
                            return (
                                <li key={item.id}>
                                    <button
                                        className="election-row"
                                        aria-current={current || undefined}
                                        onClick={() => openElection(item.id)}
                                        disabled={busy}
                                    >
                                        <span>{item.title}</span>
                                        <StatusTag status={item.status} />
                                    </button>
                                </li>
                            );
                        })}
                    </ul>

                    <section className="admin-places">
                        <h2>Constituencies</h2>
                        <div>
                            {states.map((state) => {
                                const names = constituencies.filter((place) => place.state === state).map((place) => place.name);
                                return (
                                    <details key={state}>
                                        <summary>{state} <span className="muted">{names.length}</span></summary>
                                        <ul>{names.map((name) => <li key={name}>{name}</li>)}</ul>
                                    </details>
                                );
                            })}
                        </div>
                        <form className="form" onSubmit={addConstituency}>
                            <Field label="State" name="state" form={newPlace} setForm={setNewPlace} required maxLength={100} list="known-states" />
                            <datalist id="known-states">{states.map((state) => <option key={state} value={state} />)}</datalist>
                            <Field label="New constituency" name="name" form={newPlace} setForm={setNewPlace} required maxLength={100} />
                            <button className="btn btn-quiet" disabled={busy}>Add constituency</button>
                        </form>
                    </section>
                </div>

                <div className="admin-main">
                    {creating && (
                        <form className="panel form" onSubmit={createElection}>
                            <h2>New election</h2>
                            <Field label="Title" name="title" form={newElection} setForm={setNewElection} required maxLength={150} />
                            <Field label="Description" name="description" form={newElection} setForm={setNewElection} maxLength={1000} />
                            <div className="form-pair">
                                <Field label="Planned start" name="startDate" type="date" form={newElection} setForm={setNewElection} />
                                <Field label="Planned end" name="endDate" type="date" form={newElection} setForm={setNewElection} />
                            </div>
                            <div className="btn-row">
                                <button className="btn btn-primary" disabled={busy}>Create election</button>
                                <button type="button" className="btn btn-quiet" onClick={() => setCreating(false)}>Cancel</button>
                            </div>
                        </form>
                    )}

                    {!creating && !election && (
                        <div className="panel">
                            <h2>{elections.length ? 'Choose an election' : 'Create your first election'}</h2>
                            <p className="muted">
                                {elections.length
                                    ? 'Open one from the list to manage it or see its results.'
                                    : 'Then add parties and at least two candidates, and start it.'}
                            </p>
                        </div>
                    )}

                    {!creating && election && (
                        <section className="panel admin-election">
                            <div className="admin-election-head">
                                <div>
                                    <h2>{election.title}</h2>
                                    {election.description && <p className="muted">{election.description}</p>}
                                </div>
                                {election.status === 'UPCOMING' && (
                                    <button
                                        className="btn btn-primary"
                                        disabled={busy || !ready}
                                        onClick={() => changeStatus('start',
                                            'Start this election? Parties and candidates can no longer be changed.',
                                            'Election started')}
                                    >
                                        Start election
                                    </button>
                                )}
                                {election.status === 'ACTIVE' && (
                                    <button
                                        className="btn btn-danger"
                                        disabled={busy}
                                        onClick={() => changeStatus('end',
                                            'End this election? This cannot be undone.', 'Election ended')}
                                    >
                                        End election
                                    </button>
                                )}
                            </div>

                            {upcoming && !ready && (
                                <p className="message waiting">
                                    {shortPlaces.length > 0
                                        ? `Each constituency needs at least two candidates. Add one more in ${shortPlaces.join(', ')}.`
                                        : 'Add a party and at least two candidates to start this election.'}
                                </p>
                            )}

                            {results ? (
                                <div className="admin-results">
                                    <h3>Results: {results.totalVotes} {results.totalVotes === 1 ? 'vote' : 'votes'}</h3>
                                    {results.constituencies.map((place) => (
                                        <table className="admin-table" key={place.constituencyId}>
                                            <caption>{place.name}, {place.state}, {place.totalVotes} {place.totalVotes === 1 ? 'vote' : 'votes'}</caption>
                                            <thead><tr><th>Candidate</th><th>Votes</th><th>Share</th></tr></thead>
                                            <tbody>
                                                {place.candidates.map((c) => {
                                                    const share = place.totalVotes ? (c.votes / place.totalVotes) * 100 : 0;
                                                    return (
                                                        <tr key={c.candidateId}>
                                                            <td><strong>{c.name}</strong><br /><span className="muted">{c.partyName}</span></td>
                                                            <td>{c.votes}</td>
                                                            <td className="share">
                                                                {share.toFixed(1)}%
                                                                <span className="share-bar"><span style={{ width: `${share}%` }}></span></span>
                                                            </td>
                                                        </tr>
                                                    );
                                                })}
                                            </tbody>
                                        </table>
                                    ))}
                                </div>
                            ) : (
                                <>
                                    <div>
                                        <div className="admin-section-head">
                                            <h3>Parties</h3>
                                            {upcoming && (
                                                <button className="btn btn-quiet" onClick={() => setEditing({ type: 'party' })}>Add party</button>
                                            )}
                                        </div>
                                        {detail.parties.length === 0 && <p className="muted">No parties yet.</p>}
                                        <ul className="admin-items">
                                            {detail.parties.map((p) => (
                                                <li key={p.id}>
                                                    <div>
                                                        <strong>{p.partyName}</strong>
                                                        {p.leaderName && <p className="muted">Led by {p.leaderName}</p>}
                                                    </div>
                                                    <PartySymbol party={p} />
                                                    {upcoming && (
                                                        <button className="link-button" aria-label={`Edit ${p.partyName}`}
                                                            onClick={() => setEditing({ type: 'party', item: p })}>Edit</button>
                                                    )}
                                                </li>
                                            ))}
                                        </ul>
                                    </div>
                                    <div>
                                        <div className="admin-section-head">
                                            <h3>Candidates</h3>
                                            {upcoming && (
                                                <button className="btn btn-quiet"
                                                    disabled={detail.parties.length === 0 || constituencies.length === 0}
                                                    onClick={() => setEditing({ type: 'candidate' })}>Add candidate</button>
                                            )}
                                        </div>
                                        {detail.candidates.length === 0 && (
                                            <p className="muted">No candidates yet. You need a party and a constituency first.</p>
                                        )}
                                        <ul className="admin-items">
                                            {detail.candidates.map((c) => (
                                                <li key={c.id}>
                                                    <CandidatePhoto candidate={c} className="admin-photo" />
                                                    <div>
                                                        <strong>{c.name}</strong>
                                                        <p className="muted">{c.party.partyName}, {c.constituency.name}, {c.constituency.state}</p>
                                                    </div>
                                                    {upcoming && (
                                                        <span className="btn-row">
                                                            <button className="link-button" aria-label={`Edit ${c.name}`}
                                                                onClick={() => setEditing({ type: 'candidate', item: c })}>Edit</button>
                                                            <button className="link-button" aria-label={`Remove ${c.name}`}
                                                                onClick={() => removeCandidate(c)}>Remove</button>
                                                        </span>
                                                    )}
                                                </li>
                                            ))}
                                        </ul>
                                    </div>
                                </>
                            )}

                            {election.status !== 'UPCOMING' && (
                                <div className="admin-audit">
                                    <button className="btn btn-quiet" onClick={checkBallots} disabled={busy}>
                                        Check ballots for tampering
                                    </button>
                                    {audit && (
                                        <div className={`message ${audit.valid ? '' : 'error'}`}>
                                            <strong>
                                                {audit.valid
                                                    ? `No tampering found. Ballots checked: ${audit.ballotsChecked}`
                                                    : 'Tampering detected'}
                                            </strong>
                                            {audit.problems.map((problem) => <p key={problem}>{problem}</p>)}
                                            <p className="audit-hash">Final hash: {audit.chainHead}</p>
                                        </div>
                                    )}
                                </div>
                            )}
                        </section>
                    )}

                    {!creating && upcoming && editing?.type === 'party' && (
                        <PartyForm key={editing.item?.id ?? 'new'} party={editing.item} busy={busy}
                            onSave={saveItem('parties', 'Party saved')} onCancel={() => setEditing(null)} />
                    )}
                    {!creating && upcoming && editing?.type === 'candidate' && (
                        <CandidateForm key={editing.item?.id ?? 'new'} candidate={editing.item} parties={detail.parties}
                            constituencies={constituencies} busy={busy}
                            onSave={saveItem('candidates', 'Candidate saved')} onCancel={() => setEditing(null)} />
                    )}
                </div>
            </div>
        </AppShell>
    );
};

export default AdminDashboard;
