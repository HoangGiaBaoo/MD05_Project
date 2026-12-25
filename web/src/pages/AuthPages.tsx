import { useState, type FormEvent, type ReactNode } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import type { ApiError } from '../api/client';
import * as identity from '../api/identity';
import { useAuth } from '../auth';
import { Brand } from '../components/Layout';
import { ErrorNotice, TextField } from '../components/ui';

export const PASSWORD_HINT = 'Từ 8 ký tự, không dấu, không khoảng trắng.';

function AuthFrame({ title, children, footer }: { title: string; children: ReactNode; footer: ReactNode }) {
  return (
    <div className="auth">
      <main className="auth-card">
        <Brand />
        <h1>{title}</h1>
        {children}
        <p className="auth-footer">{footer}</p>
      </main>
      <p className="auth-disclaimer">Hệ thống mô phỏng phục vụ học tập. Không nhập thông tin người thật.</p>
    </div>
  );
}

export function LoginPage() {
  const { login, notice } = useAuth();
  const navigate = useNavigate();
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setBusy(true);
    setError(null);
    try {
      await login(String(form.get('email')), String(form.get('password')));
      navigate('/', { replace: true });
    } catch (e) {
      setError(e as ApiError);
      setBusy(false);
    }
  };

  return (
    <AuthFrame title="Đăng nhập" footer={<>Chưa có tài khoản? <Link to="/register">Đăng ký bệnh nhân</Link></>}>
      {notice && !error && <p className="notice notice-info" role="status">{notice}</p>}
      <ErrorNotice error={error} />
      <form onSubmit={submit}>
        <TextField label="Email" name="email" type="email" autoComplete="username" required autoFocus />
        <TextField label="Mật khẩu" name="password" type="password" autoComplete="current-password" required />
        <button type="submit" className="button" disabled={busy}>{busy ? 'Đang đăng nhập…' : 'Đăng nhập'}</button>
      </form>
    </AuthFrame>
  );
}

export function RegisterPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const email = String(form.get('email'));
    const password = String(form.get('password'));
    setBusy(true);
    setError(null);
    try {
      await identity.register({ fullName: String(form.get('fullName')), email, password });
      await login(email, password);
      navigate('/', { replace: true });
    } catch (e) {
      setError(e as ApiError);
      setBusy(false);
    }
  };

  return (
    <AuthFrame title="Đăng ký bệnh nhân" footer={<>Đã có tài khoản? <Link to="/login">Đăng nhập</Link></>}>
      <ErrorNotice error={error?.errors.length ? null : error} />
      <form onSubmit={submit}>
        <TextField label="Họ tên" name="fullName" autoComplete="name" required maxLength={120} error={error?.field('fullName')} autoFocus />
        <TextField label="Email" name="email" type="email" autoComplete="username" required maxLength={120} error={error?.field('email')} />
        <TextField label="Mật khẩu" name="password" type="password" autoComplete="new-password" required minLength={8} maxLength={72}
          hint={PASSWORD_HINT} error={error?.field('password')} />
        <button type="submit" className="button" disabled={busy}>{busy ? 'Đang tạo tài khoản…' : 'Tạo tài khoản'}</button>
      </form>
    </AuthFrame>
  );
}
