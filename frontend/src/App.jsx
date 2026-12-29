import { BrowserRouter as Router, Routes, Route } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import ProtectedRoute from './routes/ProtectedRoute';

// Auth Pages
import LoginPage from './modules/auth/pages/LoginPage';
import RegisterPage from './modules/auth/pages/RegisterPage';

// User Pages
import DashboardPage from './modules/dashboard/pages/DashboardPage';
import FaceVerificationPage from './modules/face-verification/pages/FaceVerificationPage';
import VotingPage from './modules/voting/pages/VotingPage';
import VoteConfirmationPage from './modules/voting/pages/VoteConfirmationPage';
import CandidatePage from './modules/candidates/pages/CandidatePage';
import FaceRegisterPage from './modules/face-register/pages/FaceRegisterPage';


// Admin Pages
import AdminDashboard from './modules/admin/pages/AdminDashboard';

// Components



function App() {
  return (
    <AuthProvider>
      <Router>
      
        <Routes>
          {/* Public Routes */}
          <Route path="/" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          

          {/* Protected Voter Routes */}
          <Route element={<ProtectedRoute requiredRole="VOTER" />}>
            <Route path="/dashboard" element={<DashboardPage />} />
             <Route path="/face-register" element={<FaceRegisterPage />} />  
            <Route path="/face-verification" element={<FaceVerificationPage />} />
            <Route path="/elections/:electionId/candidates/:candidateId" element={<CandidatePage />} />
            <Route path="/voting" element={<VotingPage />} />
            <Route path="/vote-confirmation" element={<VoteConfirmationPage />} />
          </Route>

          {/* Protected Admin Routes */}
          <Route element={<ProtectedRoute requiredRole="ADMIN" />}>
            <Route path="/admin/dashboard" element={<AdminDashboard />} />
          </Route>

          {/* Fallback Route */}
          <Route path="*" element={<LoginPage />} />
        </Routes>
      </Router>
    </AuthProvider>
  );
}

export default App;
