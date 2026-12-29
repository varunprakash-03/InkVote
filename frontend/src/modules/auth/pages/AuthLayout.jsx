import InkMark from '../../../components/InkMark';
import './AuthLayout.css';

const AuthLayout = ({ title, intro, children }) => (
    <div className="auth">
        <aside className="auth-side">
            <InkMark />
            <div>
                <p className="auth-statement">One person, one vote.</p>
                <p>Confirm it is you on camera, then cast a secret ballot.</p>
            </div>
        </aside>
        <main className="auth-main">
            <div className="auth-form">
                <h1>{title}</h1>
                <p className="muted">{intro}</p>
                {children}
            </div>
        </main>
    </div>
);

export default AuthLayout;
