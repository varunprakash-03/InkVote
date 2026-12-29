import { useState } from 'react';

/** Choose a state first, then one of its constituencies. The value is a constituency id, or '' for none. */
const ConstituencyPicker = ({ places, value, onChange, required = false, hint }) => {
    const selected = places.find((place) => String(place.id) === String(value));
    const [chosenState, setChosenState] = useState('');
    const state = selected?.state ?? chosenState;
    const states = [...new Set(places.map((place) => place.state))];

    return (
        <>
            <label className="field">
                State
                <select value={state} required={required}
                    onChange={(e) => { setChosenState(e.target.value); onChange(''); }}>
                    <option value="">Choose a state</option>
                    {states.map((name) => <option key={name}>{name}</option>)}
                </select>
            </label>
            <label className="field">
                Constituency
                <select value={value} required={required} disabled={!state} onChange={(e) => onChange(e.target.value)}>
                    <option value="">{state ? 'Choose a constituency' : 'Choose a state first'}</option>
                    {places.filter((place) => place.state === state)
                        .map((place) => <option key={place.id} value={place.id}>{place.name}</option>)}
                </select>
                {hint && <small>{hint}</small>}
            </label>
        </>
    );
};

export default ConstituencyPicker;
