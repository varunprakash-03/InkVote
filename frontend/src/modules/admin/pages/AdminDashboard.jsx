import { useCallback, useEffect, useState } from 'react';
import AppShell from '../../../components/AppShell';
import api, { errorMessage } from '../../../services/api';
import './AdminDashboard.css';

const EMPTY_ELECTION = { title: '', description: '', startDate: '', endDate: '' };
const EMPTY_PARTY = { partyName: '', symbol: '' };
const EMPTY_CANDIDATE = { name: '', manifesto: '', partyId: '' };

// Leaves out blank optional fields: the backend would reject '' as a date.
const filled = (form) => Object.fromEntries(Object.entries(form).filter(([, value]) => value !== ''));

const STATUS = {
    UPCOMING: { label: 'Not started', tone: 'waiting' },
    ACTIVE: { label: 'Active', tone: 'good' },
    COMPLETED: { label: 'Ended', tone: '' },
};

const StatusTag = ({ status }) => <span className={`tag ${STATUS[status].tone}`}>{STATUS[status].label}</span>;

const Field = ({ label, form, setForm, name, ...props }) => (
    <label className="field">
        {label}
        <input value={form[name]} onChange={(e) => setForm({ ...form, [name]: e.target.value })} {...props} />
    </label>
);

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
    const [newParty, setNewParty] = useState(EMPTY_PARTY);
    const [newCandidate, setNewCandidate] = useState(EMPTY_CANDIDATE);

    const loadOverview = useCallback(async () => {
        const [statsResponse, electionsResponse] = await Promise.all([
            api.get('/admin/stats'), api.get('/admin/elections'),
        ]);
        setStats(statsResponse.data);
        setElections(electionsResponse.data);
    }, []);

    const loadElection = async (id) => {
        const { data } = await api.get(`/admin/elections/${id}`);
        const finished = data.election.status === 'COMPLETED';
        const resultsResponse = finished ? await api.get(`/admin/elections/${id}/results`) : null;
        setDetail(data);
        setResults(resultsResponse?.data ?? null);
        setAudit(null);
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

    const addParty = (e) => {
        e.preventDefault();
        run(async () => {
            await api.post(`/admin/elections/${election.id}/parties`, filled(newParty));
            setNewParty(EMPTY_PARTY);
            await loadElection(election.id);
        }, 'Party added');
    };

    const addCandidate = (e) => {
        e.preventDefault();
        run(async () => {
            await api.post(`/admin/elections/${election.id}/candidates`, filled(newCandidate));
            setNewCandidate(EMPTY_CANDIDATE);
            await loadElection(election.id);
        }, 'Candidate added');
    };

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
                <nav className="admin-nav" aria-label="Elections">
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
                </nav>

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
                                        disabled={busy || detail.candidates.length < 2}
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

                            {election.status === 'UPCOMING' && detail.candidates.length < 2 && (
                                <p className="message waiting">Add at least two candidates to start this election.</p>
                            )}

                            {results ? (
                                <div>
                                    <h3>Results: {results.totalVotes} {results.totalVotes === 1 ? 'vote' : 'votes'}</h3>
                                    <table className="admin-table">
                                        <thead><tr><th>Candidate</th><th>Votes</th><th>Share</th></tr></thead>
                                        <tbody>
                                            {results.candidates.map((c) => {
                                                const share = results.totalVotes ? (c.votes / results.totalVotes) * 100 : 0;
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
                                </div>
                            ) : detail.candidates.length > 0 && (
                                <table className="admin-table">
                                    <thead><tr><th>Candidate</th><th>Party</th><th>Symbol</th></tr></thead>
                                    <tbody>
                                        {detail.candidates.map((c) => (
                                            <tr key={c.id}>
                                                <td><strong>{c.name}</strong></td>
                                                <td>{c.partyName}</td>
                                                <td>{c.partySymbol || 'None'}</td>
                                            </tr>
                                        ))}
                                    </tbody>
                                </table>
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

                    {!creating && election?.status === 'UPCOMING' && (
                        <div className="form-pair">
                            <form className="panel form" onSubmit={addParty}>
                                <h2>Add a party</h2>
                                <Field label="Party name" name="partyName" form={newParty} setForm={setNewParty} required maxLength={100} />
                                <Field label="Symbol" name="symbol" form={newParty} setForm={setNewParty} maxLength={50} />
                                <button className="btn btn-quiet" disabled={busy}>Add party</button>
                            </form>

                            <form className="panel form" onSubmit={addCandidate}>
                                <h2>Add a candidate</h2>
                                {detail.parties.length === 0 ? <p className="muted">Add a party first.</p> : (
                                    <>
                                        <Field label="Candidate name" name="name" form={newCandidate} setForm={setNewCandidate} required maxLength={100} />
                                        <label className="field">
                                            Party
                                            <select
                                                value={newCandidate.partyId}
                                                onChange={(e) => setNewCandidate({ ...newCandidate, partyId: e.target.value })}
                                                required
                                            >
                                                <option value="">Choose a party</option>
                                                {detail.parties.map((p) => <option key={p.id} value={p.id}>{p.partyName}</option>)}
                                            </select>
                                        </label>
                                        <Field label="Manifesto" name="manifesto" form={newCandidate} setForm={setNewCandidate} maxLength={1000} />
                                        <button className="btn btn-quiet" disabled={busy}>Add candidate</button>
                                    </>
                                )}
                            </form>
                        </div>
                    )}
                </div>
            </div>
        </AppShell>
    );
};

export default AdminDashboard;
