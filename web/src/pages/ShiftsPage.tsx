import { listShifts, type Shift } from '../api/doctor';
import { useAuth } from '../auth';
import { ErrorNotice } from '../components/ui';
import { formatDay, formatTime } from '../time';
import { useLoad } from '../useLoad';

/** Ca làm việc 30 ngày tới của bác sĩ đang đăng nhập. */
export function ShiftsPage() {
  const { user } = useAuth();
  const shifts = useLoad(() => listShifts(user!.id), [user?.id]);
  const notFound = shifts.error?.status === 404;
  return (
    <>
      <header className="page-header"><h1>Ca làm việc</h1></header>
      {notFound
        ? <p className="notice">Tài khoản này chưa có hồ sơ bác sĩ. Nhờ quản trị viên tạo hồ sơ rồi xếp ca.</p>
        : <ErrorNotice error={shifts.error} />}
      {shifts.data && <ShiftTable shifts={shifts.data} />}
    </>
  );
}

export function ShiftTable({ shifts, onCancel }: { shifts: Shift[]; onCancel?: (shift: Shift) => void }) {
  if (shifts.length === 0) return <p className="empty">Chưa có ca nào trong 30 ngày tới.</p>;
  return (
    <div className="table-scroll">
      <table>
        <thead><tr><th>Ngày</th><th>Giờ</th><th>Mỗi lượt</th><th>Trạng thái</th>{onCancel && <th><span className="sr-only">Thao tác</span></th>}</tr></thead>
        <tbody>
          {shifts.map((s) => (
            <tr key={s.id}>
              <td>{formatDay(s.startAt)}</td>
              <td>{formatTime(s.startAt)} – {formatTime(s.endAt)}</td>
              <td>{s.slotMinutes} phút</td>
              <td><span className={`status status-${s.status === 'OPEN' ? 'active' : 'cancelled'}`}>{s.status === 'OPEN' ? 'Đang mở' : 'Đã hủy'}</span></td>
              {onCancel && (
                <td className="row-action">
                  {s.status === 'OPEN' && new Date(s.startAt) > new Date() && (
                    <button type="button" className="button-quiet" onClick={() => onCancel(s)}>Hủy ca</button>
                  )}
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
