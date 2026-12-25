import { NavLink, Outlet } from 'react-router-dom';
import { ROLE_LABEL, type Role } from '../api/identity';
import { useAuth } from '../auth';

// Chỉ có mục đã làm xong; thêm màn hình nào thì thêm một dòng ở đây.
const MENU: { to: string; label: string; roles: Role[] }[] = [
  { to: '/', label: 'Trang của tôi', roles: ['PATIENT', 'DOCTOR', 'RECEPTIONIST', 'ADMIN'] },
  { to: '/admin/users', label: 'Tài khoản', roles: ['ADMIN'] },
];

export function Layout() {
  const { user, logout } = useAuth();
  if (!user) return null;
  return (
    <div className="shell">
      <aside className="sidebar">
        <Brand />
        <nav aria-label="Menu chính">
          {MENU.filter((item) => item.roles.includes(user.role)).map((item) => (
            <NavLink key={item.to} to={item.to} end>{item.label}</NavLink>
          ))}
        </nav>
        <div className="account">
          <p className="account-name">{user.fullName}</p>
          <p className="account-role">{ROLE_LABEL[user.role]}</p>
          <button type="button" className="button-quiet" onClick={logout}>Đăng xuất</button>
        </div>
      </aside>
      <main className="content"><Outlet /></main>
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
