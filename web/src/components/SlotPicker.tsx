import { useState } from 'react';
import { availableSlots, type Slot } from '../api/appointment';
import { dayFromToday, formatTime, hourOf } from '../time';
import { useLoad } from '../useLoad';
import { ErrorNotice } from './ui';

const LAST_DAY = 30;                     // server cũng chỉ nhận trong 30 ngày tới

type Props = {
  doctorId: string;
  value: Slot | null;
  onChange: (slot: Slot | null) => void;
  round: number;                         // tăng lên để tải lại khung giờ mà vẫn đứng ở ngày đang chọn
};

/** Chọn ngày rồi chọn giờ còn trống của một bác sĩ. Dùng cho cả đặt lịch mới lẫn đổi giờ. */
export function SlotPicker({ doctorId, value, onChange, round }: Props) {
  const [week, setWeek] = useState(0);
  const [date, setDate] = useState(() => dayFromToday(1).iso);
  const slots = useLoad(() => availableSlots(doctorId, date), [doctorId, date, round]);
  const days = Array.from({ length: 7 }, (_, i) => week * 7 + i).filter((n) => n <= LAST_DAY).map(dayFromToday);

  const chooseDate = (iso: string) => {
    setDate(iso);
    onChange(null);
  };

  const groups = [
    { label: 'Buổi sáng', items: slots.data?.filter((s) => hourOf(s.startAt) < 12) ?? [] },
    { label: 'Buổi chiều', items: slots.data?.filter((s) => hourOf(s.startAt) >= 12) ?? [] },
  ].filter((g) => g.items.length > 0);

  return (
    <div className="slot-picker">
      <div className="day-strip">
        <button type="button" className="button-quiet" disabled={week === 0} onClick={() => setWeek(week - 1)} aria-label="Tuần trước">‹</button>
        <div className="days" role="group" aria-label="Chọn ngày khám">
          {days.map((d) => (
            <button key={d.iso} type="button" className="day" aria-pressed={d.iso === date} onClick={() => chooseDate(d.iso)}>
              <span>{d.weekday}</span> <strong>{d.dayMonth}</strong>
            </button>
          ))}
        </div>
        <button type="button" className="button-quiet" disabled={(week + 1) * 7 > LAST_DAY} onClick={() => setWeek(week + 1)} aria-label="Tuần sau">›</button>
      </div>

      <ErrorNotice error={slots.error} />
      {!slots.data && !slots.error && <p className="empty">Đang tải khung giờ…</p>}
      {slots.data?.length === 0 && <p className="empty">Ngày này không còn khung giờ trống. Hãy chọn ngày khác.</p>}
      {groups.map((g) => (
        <fieldset key={g.label} className="slots">
          <legend>{g.label}</legend>
          {g.items.map((s) => (
            <button key={s.startAt} type="button" className="slot" aria-pressed={s.startAt === value?.startAt} onClick={() => onChange(s)}>
              {formatTime(s.startAt)}
            </button>
          ))}
        </fieldset>
      ))}
    </div>
  );
}
