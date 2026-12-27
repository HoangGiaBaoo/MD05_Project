import { useState, type FormEvent } from 'react';
import { Link, useLocation } from 'react-router-dom';
import * as appointments from '../api/appointment';
import { STATUS_LABEL, type Appointment, type AppointmentStatus, type Slot } from '../api/appointment';
import type { ApiError } from '../api/client';
import type { Role } from '../api/identity';
import { useAuth } from '../auth';
import { ExaminationForm } from '../components/ExaminationForm';
import { SlotPicker } from '../components/SlotPicker';
import { ErrorNotice, Modal, Pager, SelectField, TextField } from '../components/ui';
import { formatDay, formatTime, toIsoDay } from '../time';
import { useLoad } from '../useLoad';

const TITLE: Partial<Record<Role, string>> = { PATIENT: 'Lịch hẹn của tôi', DOCTOR: 'Lịch hẹn khám', RECEPTIONIST: 'Quầy lễ tân' };

const CHANGE_NOTICE = 2 * 3_600_000;      // bệnh nhân tự đổi, hủy được khi còn ít nhất 2 giờ (BR-06); server mới là bên quyết định

/** Một trang cho cả ba vai trò: bệnh nhân xem mọi lịch của mình, bác sĩ và lễ tân xem theo ngày. */
export function AppointmentsPage() {
  const { user } = useAuth();
  const isPatient = user?.role === 'PATIENT';
  const [date, setDate] = useState(isPatient ? '' : toIsoDay(new Date()));
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [message, setMessage] = useState<string | null>((useLocation().state as { message?: string } | null)?.message ?? null);
  const [actionError, setActionError] = useState<ApiError | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [dialog, setDialog] = useState<{ kind: 'cancel' | 'reschedule' | 'examine'; target: Appointment } | null>(null);
  const list = useLoad(() => appointments.searchAppointments({ status, from: date, to: date, page }), [status, date, page]);
  // Lịch chuyển sang "đã khám" nhờ event, chậm hơn lúc bác sĩ bấm gửi một nhịp: tự nhớ để không mời ghi kết quả lần nữa.
  const [examined, setExamined] = useState<string[]>([]);
  const items = list.data?.items.map((a) => (examined.includes(a.id) ? { ...a, status: 'COMPLETED' as const } : a));

  if (!user) return null;

  const done = (text: string) => {
    setDialog(null);
    setActionError(null);
    setMessage(text);
    void list.reload();
  };

  const run = async (target: Appointment, action: (id: string) => Promise<unknown>, text: string) => {
    setBusyId(target.id);
    try {
      await action(target.id);
      done(text);
    } catch (e) {
      setMessage(null);
      setActionError(e as ApiError);
      void list.reload();                // thường là người khác vừa đổi lịch này: cho thấy ngay trạng thái mới
    } finally {
      setBusyId(null);
    }
  };

  return (
    <>
      <header className="page-header">
        <h1>{TITLE[user.role]}</h1>
        {isPatient && <Link to="/book" className="button">Đặt lịch khám</Link>}
      </header>

      <div className="toolbar toolbar-start">
        {!isPatient && <TextField label="Ngày" type="date" value={date} onChange={(e) => { setDate(e.target.value); setPage(0); }} />}
        <SelectField label="Trạng thái" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}>
          <option value="">Tất cả</option>
          {Object.entries(STATUS_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </SelectField>
      </div>

      <ErrorNotice error={actionError ?? list.error} />
      {message && !actionError && <p className="notice notice-success" role="status">{message}</p>}

      {items?.length === 0 && <p className="empty">{isPatient ? 'Bạn chưa có lịch hẹn nào ở đây.' : 'Không có lịch hẹn nào trong ngày này.'}</p>}
      {items && items.length > 0 && (
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                <th>Giờ khám</th>
                {user.role !== 'PATIENT' && <th>Bệnh nhân</th>}
                {user.role !== 'DOCTOR' && <th>Bác sĩ</th>}
                <th>Trạng thái</th>
                <th><span className="sr-only">Thao tác</span></th>
              </tr>
            </thead>
            <tbody>
              {items.map((a) => (
                <tr key={a.id}>
                  <td><strong className="when">{formatTime(a.startAt)}</strong> {!date && formatDay(a.startAt)}</td>
                  {user.role !== 'PATIENT' && <td>{a.patientName}</td>}
                  {user.role !== 'DOCTOR' && <td>{a.doctorName}</td>}
                  <td>
                    <span className={`status status-${a.status.toLowerCase()}`}>{STATUS_LABEL[a.status]}</span>
                    {a.cancelReason && <span className="cell-note">{a.cancelReason}</span>}
                  </td>
                  <td className="row-action">
                    <RowActions appointment={a} role={user.role} busy={busyId === a.id}
                      onConfirm={() => run(a, appointments.confirmAppointment, `Đã xác nhận lịch ${formatTime(a.startAt)} của ${a.patientName}.`)}
                      onNoShow={() => run(a, appointments.markNoShow, `Đã đánh dấu ${a.patientName} không đến.`)}
                      onExamine={() => setDialog({ kind: 'examine', target: a })}
                      onReschedule={() => setDialog({ kind: 'reschedule', target: a })}
                      onCancel={() => setDialog({ kind: 'cancel', target: a })} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pager data={list.data} onPage={setPage} />

      {dialog?.kind === 'examine' && (
        <ExaminationForm appointment={dialog.target} onClose={() => { setDialog(null); void list.reload(); }}
          onSaved={() => { setExamined((old) => [...old, dialog.target.id]); done(`Đã gửi kết quả khám của ${dialog.target.patientName}.`); }} />
      )}
      {dialog?.kind === 'cancel' && (
        <CancelDialog target={dialog.target} onClose={() => setDialog(null)} onDone={() => done('Đã hủy lịch hẹn, khung giờ đã được nhả ra.')} />
      )}
      {dialog?.kind === 'reschedule' && (
        <RescheduleDialog target={dialog.target} onClose={() => setDialog(null)}
          onDone={(a) => done(`Đã đổi sang ${formatTime(a.startAt)}, ${formatDay(a.startAt)}. Lịch cần được lễ tân xác nhận lại.`)} />
      )}
    </>
  );
}

type RowProps = {
  appointment: Appointment;
  role: Role;
  busy: boolean;
  onConfirm: () => void;
  onNoShow: () => void;
  onExamine: () => void;
  onReschedule: () => void;
  onCancel: () => void;
};

/** Chỉ hiện nút bấm được. Server vẫn kiểm lại tất cả. */
function RowActions({ appointment: a, role, busy, onConfirm, onNoShow, onExamine, onReschedule, onCancel }: RowProps) {
  const active: AppointmentStatus[] = ['PENDING', 'CONFIRMED'];
  const started = new Date(a.startAt) <= new Date();
  if (!active.includes(a.status) || (role === 'PATIENT' && started)) return null;
  if (role === 'PATIENT' && new Date(a.startAt).getTime() - Date.now() < CHANGE_NOTICE) {
    return <span className="cell-note">Sát giờ khám, cần đổi hay hủy thì liên hệ quầy lễ tân.</span>;
  }
  return (
    <>
      {role === 'RECEPTIONIST' && a.status === 'PENDING' && !started && (
        <button type="button" className="button" disabled={busy} onClick={onConfirm}>Xác nhận</button>
      )}
      {role === 'DOCTOR' && a.status === 'CONFIRMED' && <button type="button" className="button" disabled={busy} onClick={onExamine}>Ghi kết quả khám</button>}
      {role !== 'PATIENT' && a.status === 'CONFIRMED' && started && (
        <button type="button" className="button-quiet" disabled={busy} onClick={onNoShow}>Không đến</button>
      )}
      {role !== 'DOCTOR' && !started && <button type="button" className="button-quiet" disabled={busy} onClick={onReschedule}>Đổi giờ</button>}
      {role !== 'DOCTOR' && <button type="button" className="button-quiet" disabled={busy} onClick={onCancel}>Hủy lịch</button>}
    </>
  );
}

function CancelDialog({ target, onClose, onDone }: { target: Appointment; onClose: () => void; onDone: () => void }) {
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const reason = String(new FormData(event.currentTarget).get('reason'));
    setBusy(true);
    try {
      await appointments.cancelAppointment(target.id, reason);
      onDone();
    } catch (e) {
      setError(e as ApiError);
      setBusy(false);
    }
  };

  return (
    <Modal title="Hủy lịch hẹn" onClose={onClose} busy={busy}>
      <p className="dialog-lead">{formatTime(target.startAt)}, {formatDay(target.startAt)} với {target.doctorName}</p>
      <form onSubmit={submit}>
        <ErrorNotice error={error?.errors.length ? null : error} />
        <TextField label="Lý do hủy" name="reason" required maxLength={500} autoFocus error={error?.field('reason')} />
        <div className="dialog-actions">
          <button type="button" className="button-quiet" disabled={busy} onClick={onClose}>Giữ lịch</button>
          <button type="submit" className="button button-danger" disabled={busy}>{busy ? 'Đang hủy…' : 'Hủy lịch'}</button>
        </div>
      </form>
    </Modal>
  );
}

function RescheduleDialog({ target, onClose, onDone }: { target: Appointment; onClose: () => void; onDone: (a: Appointment) => void }) {
  const [slot, setSlot] = useState<Slot | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const [round, setRound] = useState(0);

  const submit = async () => {
    if (!slot) return;
    setBusy(true);
    setError(null);
    try {
      onDone(await appointments.rescheduleAppointment(target.id, slot.startAt));
    } catch (e) {
      setError(e as ApiError);
      setSlot(null);
      setRound(round + 1);
      setBusy(false);
    }
  };

  return (
    <Modal title="Đổi giờ khám" onClose={onClose} busy={busy} wide>
      <p className="dialog-lead">Đang hẹn {formatTime(target.startAt)}, {formatDay(target.startAt)} với {target.doctorName}</p>
      <SlotPicker doctorId={target.doctorId} value={slot} onChange={setSlot} round={round} />
      <ErrorNotice error={error} />
      <div className="dialog-actions">
        <button type="button" className="button-quiet" disabled={busy} onClick={onClose}>Giữ giờ cũ</button>
        <button type="button" className="button" disabled={!slot || busy} onClick={submit}>{busy ? 'Đang đổi…' : 'Đổi sang giờ này'}</button>
      </div>
    </Modal>
  );
}
