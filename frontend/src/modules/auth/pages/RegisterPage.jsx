import { useEffect, useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import api, { errorMessage } from '../../../services/api';
import AuthLayout from './AuthLayout';

const RegisterPage = () => {
    const [formData, setFormData] = useState({
        fullName: '',
        voterId: '',
        constituencyId: '',
        password: '',
        confirmPassword: ''
    });
    const [error, setError] = useState('');
    const [loading, setLoading] = useState(false);
    const navigate = useNavigate();

    const [constituencies, setConstituencies] = useState(null);

    useEffect(() => {
        api.get('/public/constituencies')
            .then(({ data }) => setConstituencies(data))
            .catch((err) => setError(errorMessage(err)));
    }, []);

    const handleChange = (e) => {
        setFormData({ ...formData, [e.target.name]: e.target.value });
    };

    const handleSubmit = async (e) => {
        e.preventDefault();
        setError('');

        if (formData.password !== formData.confirmPassword) {
            setError("Passwords don't match");
            return;
        }

        setLoading(true);
        try {
            await api.post('/auth/register', {
                fullName: formData.fullName,
                voterId: formData.voterId,
                constituencyId: formData.constituencyId,
                password: formData.password
            });
            navigate('/', { state: { registered: true } });
        } catch (err) {
            setError(errorMessage(err));
            setLoading(false);
        }
    };

    return (
        <AuthLayout title="Create your voter account" intro="Next, you will register your face with your camera.">
            <form className="form" onSubmit={handleSubmit}>
                {error && <p className="message error" role="alert">{error}</p>}
                <label className="field">
                    Full name
                    <input id="fullName" name="fullName" value={formData.fullName} onChange={handleChange}
                        autoComplete="name" maxLength={100} required />
                </label>
                <label className="field">
                    Voter ID
                    <input id="voterId" name="voterId" value={formData.voterId} onChange={handleChange}
                        autoComplete="username" minLength={4} maxLength={30} required />
                    <small>4 to 30 letters, digits, dashes or underscores</small>
                </label>
                <label className="field">
                    Constituency
                    <select id="constituencyId" name="constituencyId" value={formData.constituencyId}
                        onChange={handleChange} required>
                        <option value="">Choose where you vote</option>
                        {constituencies?.map((place) => <option key={place.id} value={place.id}>{place.name}</option>)}
                    </select>
                    <small>
                        {constituencies?.length === 0
                            ? 'Registration opens after the admin adds constituencies.'
                            : 'You cannot change this later.'}
                    </small>
                </label>
                <label className="field">
                    Password
                    <input id="password" name="password" type="password" value={formData.password}
                        onChange={handleChange} autoComplete="new-password" minLength={8} maxLength={72} required />
                    <small>At least 8 characters</small>
                </label>
                <label className="field">
                    Confirm password
                    <input id="confirmPassword" name="confirmPassword" type="password"
                        value={formData.confirmPassword} onChange={handleChange} autoComplete="new-password" required />
                </label>
                <button type="submit" className="btn btn-primary" disabled={loading}>
                    {loading ? 'Creating account...' : 'Create account'}
                </button>
            </form>
            <p>Already registered? <Link to="/">Log in</Link></p>
        </AuthLayout>
    );
};

export default RegisterPage;
