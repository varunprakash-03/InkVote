import { Navigate, Outlet } from 'react-router-dom';
import { useAuth } from '../context/auth';

// Only decides what to show. The backend enforces access on every request.
const ProtectedRoute = ({ requiredRole }) => {
    const { user, isAuthenticated } = useAuth();

    if (!isAuthenticated) {
        return <Navigate to="/" replace />;
    }
    if (requiredRole && user.role !== requiredRole) {
        return <Navigate to={user.role === 'ADMIN' ? '/admin/dashboard' : '/dashboard'} replace />;
    }
    return <Outlet />;
};

export default ProtectedRoute;
