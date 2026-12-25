import { StrictMode, type ReactNode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import type { Role } from './api/identity';
import { AuthProvider, useAuth } from './auth';
import { Layout } from './components/Layout';
import { LoginPage, RegisterPage } from './pages/AuthPages';
import { HomePage } from './pages/HomePage';
import { UsersPage } from './pages/UsersPage';
import './styles.css';

function GuestOnly({ children }: { children: ReactNode }) {
  return useAuth().user ? <Navigate to="/" replace /> : children;
}

/** Chỉ để giao diện gọn gàng. Quyền thật do server kiểm ở từng API. */
function Only({ role, children }: { role?: Role; children: ReactNode }) {
  const { user } = useAuth();
  if (!user) return <Navigate to="/login" replace />;
  return role && user.role !== role ? <Navigate to="/" replace /> : children;
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<GuestOnly><LoginPage /></GuestOnly>} />
          <Route path="/register" element={<GuestOnly><RegisterPage /></GuestOnly>} />
          <Route element={<Only><Layout /></Only>}>
            <Route index element={<HomePage />} />
            <Route path="/admin/users" element={<Only role="ADMIN"><UsersPage /></Only>} />
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  </StrictMode>,
);
