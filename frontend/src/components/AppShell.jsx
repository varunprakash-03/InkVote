import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/auth';
import InkMark from './InkMark';
import './AppShell.css';

/** Top bar and page width shared by every page after login. */
const AppShell = ({ narrow = false, children }) => {
    const { user, logout } = useAuth();
    const navigate = useNavigate();

    const handleLogout = () => {
        logout();
        navigate('/');
    };

    return (
        <>
            <header className="topbar">
                <div className="topbar-inner">
                    <span className="topbar-brand"><InkMark /> InkVote</span>
                    <span className="topbar-user">
                        {user.fullName} <span className="topbar-id">{user.voterId}</span>
                    </span>
                    <button className="topbar-logout" onClick={handleLogout}>Log out</button>
                </div>
            </header>
            <main className={`page ${narrow ? 'narrow' : ''}`}>{children}</main>
        </>
    );
};

export default AppShell;
