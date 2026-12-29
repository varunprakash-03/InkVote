import { useState } from 'react';
import Field from './Field';
import ImageField from './ImageField';

const PartyForm = ({ party, busy, onSave, onCancel }) => {
    const [form, setForm] = useState({
        partyName: party?.partyName ?? '',
        leaderName: party?.leaderName ?? '',
        symbol: party?.symbol ?? '',
        symbolImageId: party?.symbolImageId ?? null,
    });

    const submit = (e) => {
        e.preventDefault();
        onSave({ ...form, leaderName: form.leaderName || null, symbol: form.symbol || null });
    };

    return (
        <form className="panel form" onSubmit={submit}>
            <h2>{party ? `Edit ${party.partyName}` : 'Add a party'}</h2>
            <div className="form-pair">
                <Field label="Party name" name="partyName" form={form} setForm={setForm} required maxLength={100} />
                <Field label="Party leader" name="leaderName" form={form} setForm={setForm} maxLength={100} />
            </div>
            <Field label="Symbol name, such as Lamp" name="symbol" form={form} setForm={setForm} maxLength={50} />
            <ImageField label="Symbol image" value={form.symbolImageId}
                onChange={(symbolImageId) => setForm((old) => ({ ...old, symbolImageId }))} />
            <div className="btn-row">
                <button className="btn btn-primary" disabled={busy}>Save party</button>
                <button type="button" className="btn btn-quiet" onClick={onCancel}>Cancel</button>
            </div>
        </form>
    );
};

export default PartyForm;
