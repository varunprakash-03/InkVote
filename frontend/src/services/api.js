import axios from 'axios';

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || 'http://localhost:8081/api',
  timeout: 30000,
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('token');
  // Public pages never say who is asking. A receipt check in particular must not be tied to a voter.
  if (token && !config.url.startsWith('/public/')) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// An expired token means the session is over. A 401 from the login form itself is just a wrong password.
api.interceptors.response.use(undefined, (error) => {
  if (error.response?.status === 401 && !error.config.url.startsWith('/auth/')) {
    localStorage.removeItem('token');
    localStorage.removeItem('user');
    window.location.assign('/');
  }
  return Promise.reject(error);
});

/** Readable text for a failed request. The backend sends { detail, errors: { field: message } }. */
export const errorMessage = (error) => {
  const data = error.response?.data;
  if (!data) return 'Cannot reach the server. Check that the backend is running.';
  const fields = Object.entries(data.errors || {}).map(([field, text]) => `${field} ${text}`);
  return fields.length > 0 ? fields.join('. ') : data.detail || 'Something went wrong. Please try again.';
};

export default api;
