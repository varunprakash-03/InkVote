import { useCallback, useEffect, useState } from 'react';
import AppShell from '../../../components/AppShell';
import ConstituencyPicker from '../../../components/ConstituencyPicker';
import api, { errorMessage } from '../../../services/api';
import Field from '../components/Field';
import './VoterListPage.css';

const EMPTY = { voterId: '', fullName: '', constituencyId: '' };
const SHOWN = 50;
const SAMPLE = 'voter_id,full_name,state,constituency\n'
    + 'TN0001,Asha Rao,Tamil Nadu,Coimbatore South\n'
    + 'TN0002,Bala Kumar,Tamil Nadu,Mylapore\n';

const VoterListPage = () => {
    const [entries, setEntries] = useState(null);
    const [stats, setStats] = useState(null);
    const [places, setPlaces] = useState([]);
    const [search, setSearch] = useState('');
    const [person, setPerson] = useState(EMPTY);
    const [notice, setNotice] = useState(null);
    const [busy, setBusy] = useState(false);

    const fail = (err) => setNotice({ error: true, text: errorMessage(err) });

    const load = useCallback(async (text) => {
        const [list, totals] = await Promise.all([
            api.get('/admin/voter-roll', { params: { search: text } }), api.get('/admin/stats'),
        ]);
        setEntries(list.data);
        setStats(totals.data);
    }, []);

    useEffect(() => {
        api.get('/public/constituencies').then(({ data }) => setPlaces(data)).catch(fail);
    }, []);

    // Waits for a pause in typing, then searches.
    useEffect(() => {
        const timer = setTimeout(() => load(search).catch(fail), search ? 300 : 0);
        return () => clearTimeout(timer);
    }, [search, load]);

    /** Runs one action and shows the text it returns. */
    const run = async (action) => {
        setBusy(true);
        setNotice(null);
        try {
            const text = await action();
            await load(search);
            setNotice({ text });
        } catch (err) {
            fail(err);
        } finally {
            setBusy(false);
        }
    };

    const importFile = (e) => {
        const file = e.target.files[0];
        e.target.value = '';
        if (!file) return;
        run(async () => {
            const form = new FormData();
            form.append('file', file);
            const { data } = await api.post('/admin/voter-roll/import', form);
            return `Import finished. Added: ${data.added}. Updated: ${data.updated}. Already correct: ${data.unchanged}.`;
        });
    };

    const addPerson = (e) => {
        e.preventDefault();
        run(async () => {
            await api.post('/admin/voter-roll', person);
            setPerson({ ...EMPTY, constituencyId: person.constituencyId });
            return `${person.fullName} is on the voter list`;
        });
    };

    const remove = (entry) => {
        if (!window.confirm(`Remove ${entry.fullName} (${entry.voterId}) from the voter list?`)) return;
        run(async () => {
            await api.delete(`/admin/voter-roll/${entry.id}`);
            return `${entry.fullName} was removed`;
        });
    };

    return (
        <AppShell>
            <div className="roll-head">
                <div>
                    <h1>Voter list</h1>
                    <p className="muted">Only people on this list can register, once each, in their own constituency.</p>
                </div>
                {stats && <p><strong>{stats.votersOnList}</strong> on the list, <strong>{stats.totalVoters}</strong> registered</p>}
            </div>

            {notice && <p className={`message roll-notice ${notice.error ? 'error' : ''}`} role="status">{notice.text}</p>}

            <div className="roll-layout">
                <section className="panel">
                    <label className="field">
                        Search by voter ID or name
                        <input type="search" value={search} onChange={(e) => setSearch(e.target.value)} maxLength={100} />
                    </label>
                    {entries?.length === 0 && (
                        <p className="muted roll-empty">
                            {search ? 'Nobody on the list matches.' : 'The list is empty. Upload a file or add one person.'}
                        </p>
                    )}
                    <ul className="roll-items">
                        {entries?.map((entry) => (
                            <li key={entry.id}>
                                <div>
                                    <strong>{entry.fullName}</strong>
                                    <p className="muted">{entry.voterId}, {entry.constituency}, {entry.state}</p>
                                </div>
                                {entry.registered ? <span className="tag good">Registered</span> : (
                                    <button className="link-button" onClick={() => remove(entry)} disabled={busy}
                                        aria-label={`Remove ${entry.fullName}`}>Remove</button>
                                )}
                            </li>
                        ))}
                    </ul>
                    {entries?.length === SHOWN && (
                        <p className="muted">Showing the first {SHOWN}. Search to find others.</p>
                    )}
                </section>

                <div className="roll-forms">
                    <section className="panel form">
                        <h2>Upload a file</h2>
                        <p className="muted">
                            A CSV file with the columns voter_id, full_name, state and constituency. In Excel, save
                            it as CSV UTF-8. If any row has a mistake, nothing is imported.
                        </p>
                        <label className="field">
                            CSV file
                            <input type="file" accept=".csv,text/csv" onChange={importFile} disabled={busy} />
                        </label>
                        <a href={`data:text/csv;charset=utf-8,${encodeURIComponent(SAMPLE)}`} download="voter-list-sample.csv">
                            Download a sample file
                        </a>
                    </section>
                    <form className="panel form" onSubmit={addPerson}>
                        <h2>Add one person</h2>
                        <Field label="Voter ID" name="voterId" form={person} setForm={setPerson} required minLength={4} maxLength={30} />
                        <Field label="Full name" name="fullName" form={person} setForm={setPerson} required maxLength={100} />
                        <ConstituencyPicker places={places} value={person.constituencyId} required
                            onChange={(constituencyId) => setPerson((old) => ({ ...old, constituencyId }))} />
                        <button className="btn btn-primary" disabled={busy}>Add to list</button>
                    </form>
                </div>
            </div>
        </AppShell>
    );
};

export default VoterListPage;
