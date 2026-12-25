import { ROLE_LABEL } from '../api/identity';
import { useAuth } from '../auth';

export function HomePage() {
  const { user } = useAuth();
  if (!user) return null;
  return (
    <>
      <header className="page-header"><h1>Trang của tôi</h1></header>
      <dl className="facts">
        <div><dt>Họ tên</dt><dd>{user.fullName}</dd></div>
        <div><dt>Email</dt><dd>{user.email}</dd></div>
        <div><dt>Vai trò</dt><dd>{ROLE_LABEL[user.role]}</dd></div>
        <div><dt>Ngày tạo tài khoản</dt><dd>{new Date(user.createdAt).toLocaleDateString('vi-VN')}</dd></div>
      </dl>
    </>
  );
}
