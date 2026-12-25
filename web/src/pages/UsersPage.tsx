import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import type { ApiError, Page } from '../api/client';
import * as identity from '../api/identity';
import { ROLE_LABEL, type Role, type User } from '../api/identity';
import { useAuth } from '../auth';
import { ErrorNotice, SelectField, TextField } from '../components/ui';
import { PASSWORD_HINT } from './AuthPages';

const STAFF_ROLES: Role[] = ['DOCTOR', 'RECEPTIONIST', 'ADMIN'];

export function UsersPage() {
  const { user: me } = useAuth();
  const [role, setRole] = useState<Role | ''>('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<User> | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const dialog = useRef<HTMLDialogElement>(null);

  const load = useCallback(async () => {
    try {
      setData(await identity.listUsers(role, page));
      setError(null);
    } catch (e) {
      setError(e as ApiError);
    }
  }, [role, page]);

  useEffect(() => {
    void load();
  }, [load]);

  const toggle = async (target: User) => {
    const next = target.status === 'ACTIVE' ? 'LOCKED' : 'ACTIVE';
    if (next === 'LOCKED' && !window.confirm(`Khóa tài khoản ${target.email}? Người này sẽ không đăng nhập được nữa.`)) return;
    setBusyId(target.id);
    try {
      await identity.changeStatus(target.id, next);
      setMessage(`Đã ${next === 'LOCKED' ? 'khóa' : 'mở khóa'} ${target.email}.`);
      await load();
    } catch (e) {
      setMessage(null);
      setError(e as ApiError);
    } finally {
      setBusyId(null);
    }
  };

  const created = (user: User) => {
    dialog.current?.close();
    setMessage(`Đã tạo tài khoản ${user.email}.`);
    void load();
  };

  return (
    <>
      <header className="page-header">
        <h1>Tài khoản</h1>
        <button type="button" className="button" onClick={() => dialog.current?.showModal()}>Tạo tài khoản</button>
      </header>

      <div className="toolbar">
        <SelectField label="Vai trò" value={role} onChange={(e) => { setRole(e.target.value as Role | ''); setPage(0); }}>
          <option value="">Tất cả</option>
          {Object.entries(ROLE_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </SelectField>
        {data && <p className="count">{data.totalItems} tài khoản</p>}
      </div>

      <ErrorNotice error={error} />
      {message && !error && <p className="notice notice-success" role="status">{message}</p>}

      {data && data.items.length === 0 && <p className="empty">Chưa có tài khoản nào thuộc vai trò này.</p>}
      {data && data.items.length > 0 && (
        <div className="table-scroll">
          <table>
            <thead><tr><th>Họ tên</th><th>Email</th><th>Vai trò</th><th>Trạng thái</th><th><span className="sr-only">Thao tác</span></th></tr></thead>
            <tbody>
              {data.items.map((u) => (
                <tr key={u.id}>
                  <td>{u.fullName}</td>
                  <td>{u.email}</td>
                  <td>{ROLE_LABEL[u.role]}</td>
                  <td><span className={`status status-${u.status.toLowerCase()}`}>{u.status === 'ACTIVE' ? 'Đang hoạt động' : 'Đã khóa'}</span></td>
                  <td className="row-action">
                    {u.id !== me?.id && (
                      <button type="button" className="button-quiet" disabled={busyId === u.id} onClick={() => toggle(u)}>
                        {u.status === 'ACTIVE' ? 'Khóa' : 'Mở khóa'}<span className="sr-only"> {u.email}</span>
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {data && data.totalPages > 1 && (
        <nav className="pager" aria-label="Phân trang">
          <button type="button" className="button-quiet" disabled={page === 0} onClick={() => setPage(page - 1)}>Trang trước</button>
          <span>Trang {data.page + 1} / {data.totalPages}</span>
          <button type="button" className="button-quiet" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Trang sau</button>
        </nav>
      )}

      <dialog ref={dialog} aria-labelledby="create-title">
        <CreateUserForm onCreated={created} onCancel={() => dialog.current?.close()} />
      </dialog>
    </>
  );
}

function CreateUserForm({ onCreated, onCancel }: { onCreated: (user: User) => void; onCancel: () => void }) {
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    setBusy(true);
    setError(null);
    try {
      const user = await identity.createUser({
        fullName: String(form.get('fullName')),
        email: String(form.get('email')),
        password: String(form.get('password')),
        role: form.get('role') as Role,
      });
      formElement.reset();
      onCreated(user);
    } catch (e) {
      setError(e as ApiError);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit}>
      <h2 id="create-title">Tạo tài khoản nhân viên</h2>
      <ErrorNotice error={error?.errors.length ? null : error} />
      <TextField label="Họ tên" name="fullName" required maxLength={120} error={error?.field('fullName')} />
      <TextField label="Email" name="email" type="email" required maxLength={120} autoComplete="off" error={error?.field('email')} />
      <TextField label="Mật khẩu ban đầu" name="password" type="password" required minLength={8} maxLength={72} autoComplete="new-password"
        hint={PASSWORD_HINT} error={error?.field('password')} />
      <SelectField label="Vai trò" name="role" defaultValue="DOCTOR" error={error?.field('role')}>
        {STAFF_ROLES.map((r) => <option key={r} value={r}>{ROLE_LABEL[r]}</option>)}
      </SelectField>
      <div className="dialog-actions">
        <button type="button" className="button-quiet" onClick={onCancel}>Hủy</button>
        <button type="submit" className="button" disabled={busy}>{busy ? 'Đang tạo…' : 'Tạo tài khoản'}</button>
      </div>
    </form>
  );
}
