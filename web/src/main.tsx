import { StrictMode, type ReactNode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import type { Role } from './api/identity';
import { AuthProvider, useAuth } from './auth';
import { Layout } from './components/Layout';
import { AppointmentsPage } from './pages/AppointmentsPage';
import { LoginPage, RegisterPage } from './pages/AuthPages';
import { BookingPage } from './pages/BookingPage';
import { DoctorsAdminPage } from './pages/DoctorsAdminPage';
import { ExaminationsPage } from './pages/ExaminationsPage';
import { HomePage } from './pages/HomePage';
import { InvoicesPage } from './pages/InvoicesPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { PatientsPage } from './pages/PatientsPage';
import { PricesPage } from './pages/PricesPage';
import { ShiftsPage } from './pages/ShiftsPage';
import { UsersPage } from './pages/UsersPage';
import './styles.css';

function GuestOnly({ children }: { children: ReactNode }) {
  return useAuth().user ? <Navigate to="/" replace /> : children;
}

/** Chỉ để giao diện gọn gàng. Quyền thật do server kiểm ở từng API. */
function Only({ roles, children }: { roles?: Role[]; children: ReactNode }) {
  const { user } = useAuth();
  if (!user) return <Navigate to="/login" replace />;
  return roles && !roles.includes(user.role) ? <Navigate to="/" replace /> : children;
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
            <Route path="/book" element={<Only roles={['PATIENT', 'RECEPTIONIST']}><BookingPage /></Only>} />
            <Route path="/appointments" element={<Only roles={['PATIENT', 'DOCTOR', 'RECEPTIONIST']}><AppointmentsPage /></Only>} />
            <Route path="/examinations" element={<Only roles={['PATIENT', 'DOCTOR']}><ExaminationsPage /></Only>} />
            <Route path="/invoices" element={<Only roles={['PATIENT', 'RECEPTIONIST', 'ADMIN']}><InvoicesPage /></Only>} />
            <Route path="/notifications" element={<Only roles={['PATIENT', 'DOCTOR']}><NotificationsPage /></Only>} />
            <Route path="/shifts" element={<Only roles={['DOCTOR']}><ShiftsPage /></Only>} />
            <Route path="/patients" element={<Only roles={['RECEPTIONIST']}><PatientsPage /></Only>} />
            <Route path="/admin/users" element={<Only roles={['ADMIN']}><UsersPage /></Only>} />
            <Route path="/admin/doctors" element={<Only roles={['ADMIN']}><DoctorsAdminPage /></Only>} />
            <Route path="/admin/prices" element={<Only roles={['ADMIN']}><PricesPage /></Only>} />
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  </StrictMode>,
);
