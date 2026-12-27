import { useState } from 'react';
import { ROLE_LABEL } from '../api/identity';
import { getMyProfile, updateMyProfile } from '../api/patient';
import { useAuth } from '../auth';
import { PatientForm } from '../components/PatientForm';
import { ErrorNotice } from '../components/ui';
import { useLoad } from '../useLoad';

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
      {user.role === 'PATIENT' && <MyProfile />}
    </>
  );
}

function MyProfile() {
  const profile = useLoad(getMyProfile, []);
  const [message, setMessage] = useState<string | null>(null);
  // Hồ sơ do event tạo ra sau khi đăng ký chừng một giây: 404 ở đây nghĩa là "chưa kịp có", không phải lỗi.
  const preparing = profile.error?.status === 404;
  return (
    <section className="section" aria-label="Hồ sơ hành chính">
      <h2>Hồ sơ hành chính</h2>
      {preparing && (
        <p className="notice">Hồ sơ của bạn đang được tạo. <button type="button" className="button-quiet" onClick={profile.reload}>Tải lại</button></p>
      )}
      {!preparing && <ErrorNotice error={profile.error} />}
      {message && <p className="notice notice-success" role="status">{message}</p>}
      {profile.data && (
        <div className="panel panel-narrow">
          <PatientForm patient={profile.data} submitLabel="Lưu hồ sơ" save={async (input) => { setMessage(null); await updateMyProfile(input); setMessage('Đã lưu hồ sơ.'); }} />
        </div>
      )}
    </section>
  );
}
