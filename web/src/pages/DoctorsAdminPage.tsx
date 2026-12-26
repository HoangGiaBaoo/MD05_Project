import { useState, type FormEvent } from 'react';
import type { ApiError } from '../api/client';
import * as doctors from '../api/doctor';
import type { Doctor, Specialty } from '../api/doctor';
import { listUsers } from '../api/identity';
import { ErrorNotice, Modal, Pager, SelectField, TextField } from '../components/ui';
import { dayFromToday, formatDay, formatTime } from '../time';
import { useLoad } from '../useLoad';
import { ShiftTable } from './ShiftsPage';

type Open = { kind: 'new' } | { kind: 'edit' | 'shifts'; doctor: Doctor } | { kind: 'specialties' } | null;

export function DoctorsAdminPage() {
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<Open>(null);
  const [message, setMessage] = useState<string | null>(null);
  const specialties = useLoad(doctors.listSpecialties, []);
  const list = useLoad(() => doctors.searchDoctors('', '', page), [page]);
  const close = () => setOpen(null);

  const saved = (text: string) => {
    close();
    setMessage(text);
    void list.reload();
  };

  return (
    <>
      <header className="page-header">
        <h1>Bác sĩ</h1>
        <div className="header-actions">
          <button type="button" className="button-quiet" onClick={() => setOpen({ kind: 'specialties' })}>Chuyên khoa</button>
          <button type="button" className="button" onClick={() => setOpen({ kind: 'new' })}>Tạo hồ sơ bác sĩ</button>
        </div>
      </header>
      <ErrorNotice error={list.error ?? specialties.error} />
      {message && <p className="notice notice-success" role="status">{message}</p>}
      {list.data?.items.length === 0 && <p className="empty">Chưa có bác sĩ nào.</p>}
      {list.data && list.data.items.length > 0 && (
        <div className="table-scroll">
          <table>
            <thead><tr><th>Họ tên</th><th>Chuyên khoa</th><th><span className="sr-only">Thao tác</span></th></tr></thead>
            <tbody>
              {list.data.items.map((d) => (
                <tr key={d.id}>
                  <td>{d.fullName}</td>
                  <td>{d.specialty.name}</td>
                  <td className="row-action">
                    <button type="button" className="button-quiet" onClick={() => setOpen({ kind: 'shifts', doctor: d })}>Ca làm việc</button>
                    <button type="button" className="button-quiet" onClick={() => setOpen({ kind: 'edit', doctor: d })}>Sửa</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pager data={list.data} onPage={setPage} />

      {open?.kind === 'new' && (
        <Modal title="Tạo hồ sơ bác sĩ" onClose={close}><DoctorForm doctor={null} specialties={specialties.data ?? []} onSaved={saved} onCancel={close} /></Modal>
      )}
      {open?.kind === 'edit' && (
        <Modal title="Sửa hồ sơ bác sĩ" onClose={close}><DoctorForm doctor={open.doctor} specialties={specialties.data ?? []} onSaved={saved} onCancel={close} /></Modal>
      )}
      {open?.kind === 'shifts' && (
        <Modal title={`Ca làm việc của ${open.doctor.fullName}`} onClose={close} wide><ShiftManager doctor={open.doctor} onClose={close} /></Modal>
      )}
      {open?.kind === 'specialties' && (
        <Modal title="Chuyên khoa" onClose={close}><SpecialtyManager specialties={specialties.data ?? []} onChanged={specialties.reload} onClose={close} /></Modal>
      )}
    </>
  );
}

type DoctorFormProps = { doctor: Doctor | null; specialties: Specialty[]; onSaved: (message: string) => void; onCancel: () => void };

function DoctorForm({ doctor, specialties, onSaved, onCancel }: DoctorFormProps) {
  // Hồ sơ bác sĩ luôn gắn với một tài khoản đã có: bác sĩ đăng nhập bằng tài khoản đó để xem lịch của mình.
  const accounts = useLoad(async () => (doctor ? [] : (await listUsers('DOCTOR', 0, 100)).items), [doctor?.id]);
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const input = { specialtyId: String(form.get('specialtyId')), description: String(form.get('description')).trim() };
    setBusy(true);
    setError(null);
    try {
      if (doctor) {
        await doctors.updateDoctor(doctor.id, { ...input, fullName: String(form.get('fullName')).trim() });
        onSaved(`Đã lưu hồ sơ ${doctor.fullName}.`);
      } else {
        const account = accounts.data?.find((u) => u.id === form.get('userId'));
        if (!account) return;
        await doctors.createDoctor({ ...input, userId: account.id, fullName: account.fullName });
        onSaved(`Đã tạo hồ sơ ${account.fullName}. Xếp ca để bệnh nhân đặt lịch được.`);
      }
    } catch (e) {
      setError(e as ApiError);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit}>
      <ErrorNotice error={accounts.error ?? (error?.errors.length ? null : error)} />
      {doctor
        ? <TextField label="Họ tên" name="fullName" required maxLength={120} defaultValue={doctor.fullName} error={error?.field('fullName')} />
        : (
          <SelectField label="Tài khoản" name="userId" required defaultValue="" hint="Chỉ hiện tài khoản vai trò Bác sĩ. Chưa có thì tạo ở trang Tài khoản.">
            <option value="" disabled>Chọn tài khoản</option>
            {accounts.data?.map((u) => <option key={u.id} value={u.id}>{u.fullName} ({u.email})</option>)}
          </SelectField>
        )}
      <SelectField label="Chuyên khoa" name="specialtyId" required defaultValue={doctor?.specialty.id ?? ''} error={error?.field('specialtyId')}>
        <option value="" disabled>Chọn chuyên khoa</option>
        {specialties.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
      </SelectField>
      <TextField label="Giới thiệu ngắn" name="description" maxLength={500} defaultValue={doctor?.description ?? ''} error={error?.field('description')} />
      <div className="dialog-actions">
        <button type="button" className="button-quiet" onClick={onCancel}>Đóng</button>
        <button type="submit" className="button" disabled={busy}>{busy ? 'Đang lưu…' : 'Lưu'}</button>
      </div>
    </form>
  );
}

function ShiftManager({ doctor, onClose }: { doctor: Doctor; onClose: () => void }) {
  const shifts = useLoad(() => doctors.listShifts(doctor.id), [doctor.id]);
  const [error, setError] = useState<ApiError | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const run = async (action: () => Promise<unknown>, text: string) => {
    setError(null);
    setMessage(null);
    try {
      await action();
      setMessage(text);
      await shifts.reload();
    } catch (e) {
      setError(e as ApiError);
    }
  };

  const add = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    void run(() => doctors.openShift(doctor.id, {
      date: String(form.get('date')),
      startTime: String(form.get('startTime')),
      endTime: String(form.get('endTime')),
      slotMinutes: Number(form.get('slotMinutes')),
    }), 'Đã thêm ca làm việc.');
  };

  const cancel = (shift: doctors.Shift) => {
    const when = `${formatTime(shift.startAt)} – ${formatTime(shift.endAt)}, ${formatDay(shift.startAt)}`;
    if (!window.confirm(`Hủy ca ${when}? Mọi lịch hẹn chưa khám trong ca sẽ bị hủy theo.`)) return;
    void run(() => doctors.cancelShift(shift.id), 'Đã hủy ca. Các lịch hẹn trong ca đang được hủy theo.');
  };

  return (
    <>
      <form className="shift-form" onSubmit={add}>
        <TextField label="Ngày" name="date" type="date" required min={dayFromToday(0).iso} defaultValue={dayFromToday(1).iso} error={error?.field('date')} />
        <TextField label="Từ" name="startTime" type="time" required defaultValue="08:00" error={error?.field('startTime')} />
        <TextField label="Đến" name="endTime" type="time" required defaultValue="11:30" error={error?.field('endTime')} />
        <TextField label="Phút mỗi lượt" name="slotMinutes" type="number" required min={5} max={120} defaultValue={30} error={error?.field('slotMinutes')} />
        <button type="submit" className="button">Thêm ca</button>
      </form>
      <ErrorNotice error={shifts.error ?? (error?.errors.length ? null : error)} />
      {message && <p className="notice notice-success" role="status">{message}</p>}
      <div className="scroll-area">{shifts.data && <ShiftTable shifts={shifts.data} onCancel={cancel} />}</div>
      <div className="dialog-actions"><button type="button" className="button-quiet" onClick={onClose}>Đóng</button></div>
    </>
  );
}

function SpecialtyManager({ specialties, onChanged, onClose }: { specialties: Specialty[]; onChanged: () => Promise<void>; onClose: () => void }) {
  const [editing, setEditing] = useState<Specialty | null>(null);
  const [error, setError] = useState<ApiError | null>(null);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const input = { code: String(form.get('code')).trim().toUpperCase(), name: String(form.get('name')).trim() };
    setError(null);
    try {
      await (editing ? doctors.updateSpecialty(editing.id, input) : doctors.createSpecialty(input));
      formElement.reset();
      setEditing(null);
      await onChanged();
    } catch (e) {
      setError(e as ApiError);
    }
  };

  return (
    <>
      <ul className="plain-list">
        {specialties.map((s) => (
          <li key={s.id}>
            <span>{s.name} <code>{s.code}</code></span>
            <button type="button" className="button-quiet" onClick={() => setEditing(s)}>Sửa<span className="sr-only"> {s.name}</span></button>
          </li>
        ))}
      </ul>
      <form key={editing?.id ?? 'new'} onSubmit={submit}>
        <ErrorNotice error={error?.errors.length ? null : error} />
        <TextField label={editing ? `Tên mới của ${editing.name}` : 'Tên chuyên khoa mới'} name="name" required maxLength={100} defaultValue={editing?.name}
          error={error?.field('name')} />
        <TextField label="Mã" name="code" required maxLength={30} defaultValue={editing?.code} hint="Chữ không dấu, số và gạch dưới, ví dụ TIM_MACH." error={error?.field('code')} />
        <div className="dialog-actions">
          <button type="button" className="button-quiet" onClick={editing ? () => setEditing(null) : onClose}>{editing ? 'Bỏ sửa' : 'Đóng'}</button>
          <button type="submit" className="button">{editing ? 'Lưu' : 'Thêm chuyên khoa'}</button>
        </div>
      </form>
    </>
  );
}
