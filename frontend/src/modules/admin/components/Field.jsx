const Field = ({ label, form, setForm, name, multiline = false, ...props }) => {
    const Input = multiline ? 'textarea' : 'input';
    return (
        <label className="field">
            {label}
            <Input value={form[name]} onChange={(e) => setForm({ ...form, [name]: e.target.value })} {...props} />
        </label>
    );
};

export default Field;
