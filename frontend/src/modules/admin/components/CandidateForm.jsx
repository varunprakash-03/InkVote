import { useState } from 'react';
import ConstituencyPicker from '../../../components/ConstituencyPicker';
import Field from './Field';
import ImageField from './ImageField';

const EMPTY_TERM = { office: '', startYear: '', endYear: '', workDone: '' };
const THIS_YEAR = new Date().getFullYear();

const CandidateForm = ({ candidate, parties, constituencies, busy, onSave, onCancel }) => {
    const [form, setForm] = useState({
        name: candidate?.name ?? '',
        partyId: candidate?.party.id ?? '',
        constituencyId: candidate?.constituency.id ?? '',
        photoId: candidate?.photoId ?? null,
        manifesto: candidate?.manifesto ?? '',
        biography: candidate?.biography ?? '',
    });
    const [terms, setTerms] = useState(() => (candidate?.terms ?? []).map((term) => ({
        ...term, endYear: term.endYear ?? '', workDone: term.workDone ?? '',
    })));

    const setTerm = (index, value) => setTerms(terms.map((term, i) => (i === index ? value : term)));

    const submit = (e) => {
        e.preventDefault();
        onSave({
            ...form,
            manifesto: form.manifesto || null,
            biography: form.biography || null,
            terms: terms.map((term) => ({ ...term, endYear: term.endYear || null, workDone: term.workDone || null })),
        });
    };

    return (
        <form className="panel form" onSubmit={submit}>
            <h2>{candidate ? `Edit ${candidate.name}` : 'Add a candidate'}</h2>
            <div className="form-pair">
                <Field label="Candidate name" name="name" form={form} setForm={setForm} required maxLength={100} />
                <label className="field">
                    Party
                    <select value={form.partyId} onChange={(e) => setForm({ ...form, partyId: e.target.value })} required>
                        <option value="">Choose one</option>
                        {parties.map((party) => <option key={party.id} value={party.id}>{party.partyName}</option>)}
                    </select>
                </label>
            </div>
            <div className="form-pair">
                <ConstituencyPicker places={constituencies} value={form.constituencyId} required
                    onChange={(constituencyId) => setForm((old) => ({ ...old, constituencyId }))} />
            </div>
            <ImageField label="Photo" value={form.photoId}
                onChange={(photoId) => setForm((old) => ({ ...old, photoId }))} />
            <Field label="Manifesto" name="manifesto" multiline rows={6} form={form} setForm={setForm} maxLength={5000} />
            <Field label="About the candidate" name="biography" multiline rows={4} form={form} setForm={setForm} maxLength={3000} />

            <fieldset className="term-fields">
                <legend>Past terms</legend>
                {terms.map((term, index) => (
                    <div className="term-field" key={index}>
                        <Field label="Office held, such as Ward member" name="office" form={term}
                            setForm={(value) => setTerm(index, value)} required maxLength={150} />
                        <div className="form-pair">
                            <Field label="From year" name="startYear" type="number" min={1900} max={THIS_YEAR} form={term}
                                setForm={(value) => setTerm(index, value)} required />
                            <Field label="To year (empty if still in office)" name="endYear" type="number"
                                min={term.startYear || 1900} max={2100} form={term}
                                setForm={(value) => setTerm(index, value)} />
                        </div>
                        <Field label="What they did in this term" name="workDone" multiline rows={3} form={term}
                            setForm={(value) => setTerm(index, value)} maxLength={2000} />
                        <button type="button" className="link-button"
                            onClick={() => setTerms(terms.filter((_, i) => i !== index))}>
                            Remove this term
                        </button>
                    </div>
                ))}
                {terms.length < 10 && (
                    <button type="button" className="btn btn-quiet" onClick={() => setTerms([...terms, EMPTY_TERM])}>
                        Add a past term
                    </button>
                )}
            </fieldset>

            <div className="btn-row">
                <button className="btn btn-primary" disabled={busy}>Save candidate</button>
                <button type="button" className="btn btn-quiet" onClick={onCancel}>Cancel</button>
            </div>
        </form>
    );
};

export default CandidateForm;
