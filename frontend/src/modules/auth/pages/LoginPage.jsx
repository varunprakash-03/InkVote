import { useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';
import { useAuth } from '../../../context/auth';
import { errorMessage } from '../../../services/api';
import AuthLayout from './AuthLayout';

const LoginPage = () => {
    const [formData, setFormData] = useState({
        voterId: '',
        password: ''
    });

    const [error, setError] = useState('');
    const [loading, setLoading] = useState(false);

    const { login } = useAuth();
    const navigate = useNavigate();
    const registered = useLocation().state?.registered;

    const handleChange = (e) => {
        setFormData({
            ...formData,
            [e.target.name]: e.target.value
        });
    };

    const handleSubmit = async (e) => {
        e.preventDefault();
        setError('');
        setLoading(true);

        try {
            const user = await login(formData);

            if (user.role === 'ADMIN') {
                navigate('/admin/dashboard');
            } else {
                navigate('/dashboard');
            }

        } catch (err) {
            setError(errorMessage(err));
        } finally {
            setLoading(false);
        }
    };

    return (
        <AuthLayout title="Log in" intro="Voters and admins both log in here.">
            <form className="form" onSubmit={handleSubmit}>
                {registered && !error && <p className="message">Account created. Log in to continue.</p>}
                {error && <p className="message error" role="alert">{error}</p>}
                <label className="field">
                    Voter ID
                    <input id="voterId" name="voterId" value={formData.voterId} onChange={handleChange}
                        autoComplete="username" required />
                </label>
                <label className="field">
                    Password
                    <input id="password" name="password" type="password" value={formData.password}
                        onChange={handleChange} autoComplete="current-password" required />
                </label>
                <button type="submit" className="btn btn-primary" disabled={loading}>
                    {loading ? 'Logging in...' : 'Log in'}
                </button>
            </form>
            <p>New voter? <Link to="/register">Create an account</Link></p>
            <p>Already voted? <Link to="/receipt">Check your receipt</Link></p>
        </AuthLayout>
    );
};

export default LoginPage;
