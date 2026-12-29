import { NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/auth';
import InkMark from './InkMark';
import './AppShell.css';

const LINKS = {
    VOTER: [['/dashboard', 'Vote'], ['/results', 'Results'], ['/receipt', 'Check receipt']],
    ADMIN: [['/admin/dashboard', 'Elections'], ['/admin/voters', 'Voter list']],
};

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
                    <nav className="topbar-nav" aria-label="Main">
                        {LINKS[user.role].map(([to, label]) => <NavLink key={to} to={to}>{label}</NavLink>)}
                    </nav>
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
