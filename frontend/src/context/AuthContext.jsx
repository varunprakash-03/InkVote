import { useState } from 'react';
import api from '../services/api';
import { AuthContext } from './auth';

const readStoredUser = () => {
    try {
        return localStorage.getItem('token') ? JSON.parse(localStorage.getItem('user')) : null;
    } catch {
        return null;
    }
};

export const AuthProvider = ({ children }) => {
    const [user, setUser] = useState(readStoredUser);

    const login = async (credentials) => {
        const { data } = await api.post('/auth/login', credentials);
        const { token, ...profile } = data;
        localStorage.setItem('token', token);
        localStorage.setItem('user', JSON.stringify(profile));
        setUser(profile);
        return profile;
    };

    const logout = () => {
        localStorage.removeItem('token');
        localStorage.removeItem('user');
        setUser(null);
    };

    return (
        <AuthContext.Provider value={{ user, isAuthenticated: !!user, login, logout }}>
            {children}
        </AuthContext.Provider>
    );
};
