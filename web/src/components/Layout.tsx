import { useEffect } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import { ROLE_LABEL, type Role } from '../api/identity';
import { countUnread } from '../api/notification';
import { useAuth } from '../auth';
import { useLoad } from '../useLoad';

// Chỉ có mục đã làm xong; thêm màn hình nào thì thêm một dòng ở đây.
const MENU: { to: string; label: string; roles: Role[] }[] = [
  { to: '/', label: 'Trang của tôi', roles: ['PATIENT', 'DOCTOR', 'RECEPTIONIST', 'ADMIN'] },
  { to: '/book', label: 'Đặt lịch khám', roles: ['PATIENT'] },
  { to: '/appointments', label: 'Lịch hẹn', roles: ['PATIENT', 'DOCTOR', 'RECEPTIONIST'] },
  { to: '/examinations', label: 'Kết quả khám', roles: ['PATIENT', 'DOCTOR'] },
  { to: '/invoices', label: 'Hóa đơn', roles: ['PATIENT', 'RECEPTIONIST', 'ADMIN'] },
  { to: '/shifts', label: 'Ca làm việc', roles: ['DOCTOR'] },
  { to: '/patients', label: 'Bệnh nhân', roles: ['RECEPTIONIST'] },
  { to: '/admin/users', label: 'Tài khoản', roles: ['ADMIN'] },
  { to: '/admin/doctors', label: 'Bác sĩ', roles: ['ADMIN'] },
  { to: '/admin/prices', label: 'Bảng giá', roles: ['ADMIN'] },
  { to: '/notifications', label: 'Thông báo', roles: ['PATIENT', 'DOCTOR'] },
];

export type LayoutContext = { unread: number | null; reloadUnread: () => void };
const UNREAD_INTERVAL = 30_000;

export function Layout() {
  const { user, logout } = useAuth();
  const { pathname } = useLocation();
  const notified = user?.role === 'PATIENT' || user?.role === 'DOCTOR';     // hai vai trò còn lại không có thông báo nào
  // notification-service chết thì chỉ mất con số bên cạnh menu, các trang khác vẫn dùng bình thường.
  const unread = useLoad(async () => (notified ? countUnread() : 0), [notified]);
  useEffect(() => {
    void unread.reload();
    const timer = setInterval(unread.reload, UNREAD_INTERVAL);
    return () => clearInterval(timer);
  }, [pathname]);
  if (!user) return null;
  return (
    <div className="shell">
      <aside className="sidebar">
        <Brand />
        <nav aria-label="Menu chính">
          {MENU.filter((item) => item.roles.includes(user.role)).map((item) => (
            <NavLink key={item.to} to={item.to} end>
              {item.label}
              {item.to === '/notifications' && !!unread.data && <span className="badge">{unread.data}<span className="sr-only"> chưa đọc</span></span>}
            </NavLink>
          ))}
        </nav>
        <div className="account">
          <p className="account-name">{user.fullName}</p>
          <p className="account-role">{ROLE_LABEL[user.role]}</p>
          <button type="button" className="button-quiet" onClick={logout}>Đăng xuất</button>
        </div>
      </aside>
      <main className="content"><Outlet context={{ unread: unread.data, reloadUnread: unread.reload } satisfies LayoutContext} /></main>
    </div>
  );
}

export function Brand() {
  return (
    <p className="brand">
      <img src="/favicon.svg" alt="" width="28" height="28" /> Bệnh viện Demo
    </p>
  );
}
