import { useState, type FormEvent } from 'react';
import type { Appointment } from '../api/appointment';
import { CONSULTATION, listServicePrices } from '../api/billing';
import type { ApiError } from '../api/client';
import { recordExamination } from '../api/examination';
import { formatDay, formatTime } from '../time';
import { useLoad } from '../useLoad';
import { ErrorNotice, Modal, TextAreaField } from './ui';

/** Bác sĩ ghi kết quả một lần, gửi rồi không sửa được. */
export function ExaminationForm({ appointment, onClose, onSaved }: { appointment: Appointment; onClose: () => void; onSaved: () => void }) {
  const prices = useLoad(listServicePrices, []);
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const early = new Date(appointment.startAt) > new Date();
  const services = prices.data?.filter((p) => p.code !== CONSULTATION) ?? [];

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name)).trim();
    setBusy(true);
    setError(null);
    try {
      await recordExamination({
        appointmentId: appointment.id,
        symptoms: text('symptoms'),
        diagnosis: text('diagnosis'),
        conclusion: text('conclusion'),
        items: services.map((s) => ({ code: s.code, quantity: Number(form.get(`service-${s.code}`)) })).filter((i) => i.quantity > 0),
      });
      onSaved();
    } catch (e) {
      setError(e as ApiError);
      setBusy(false);
    }
  };

  return (
    <Modal title="Ghi kết quả khám" onClose={onClose} busy={busy} wide>
      <p className="dialog-lead">{appointment.patientName}, hẹn {formatTime(appointment.startAt)}, {formatDay(appointment.startAt)}</p>
      {early && <p className="notice">Lịch này chưa tới giờ khám. Kiểm lại đúng bệnh nhân trước khi gửi.</p>}
      <form onSubmit={submit}>
        <TextAreaField label="Triệu chứng" name="symptoms" required maxLength={2000} rows={2} autoFocus error={error?.field('symptoms')} />
        <TextAreaField label="Chẩn đoán" name="diagnosis" required maxLength={2000} rows={2} error={error?.field('diagnosis')} />
        <TextAreaField label="Kết luận và dặn dò" name="conclusion" required maxLength={2000} rows={3} error={error?.field('conclusion')} />
        {prices.error && (
          <p className="notice">
            Chưa tải được danh sách dịch vụ. Bạn vẫn gửi được kết quả, nhưng hóa đơn sẽ chỉ có tiền khám.{' '}
            <button type="button" className="button-quiet" onClick={prices.reload}>Tải lại</button>
          </p>
        )}
        {services.length > 0 && (
          <fieldset className="services">
            <legend>Dịch vụ đã làm <span className="field-hint">Số lần, không làm thì để 0</span></legend>
            {/* Enter ở ô số không được gửi luôn cả phiếu: gửi rồi là không sửa được. */}
            {services.map((s) => (
              <label key={s.code}>
                <span>{s.name}</span>
                <input type="number" name={`service-${s.code}`} min={0} max={99} defaultValue={0}
                  onKeyDown={(e) => { if (e.key === 'Enter') e.preventDefault(); }} />
              </label>
            ))}
          </fieldset>
        )}
        <ErrorNotice error={error?.errors.length ? null : error} />
        <p className="field-hint">Gửi rồi thì không sửa được. Bệnh nhân xem được ngay, hóa đơn được lập tự động.</p>
        <div className="dialog-actions">
          <button type="button" className="button-quiet" disabled={busy} onClick={onClose}>Để sau</button>
          <button type="submit" className="button" disabled={busy || (!prices.data && !prices.error)}>{busy ? 'Đang gửi…' : 'Gửi kết quả'}</button>
        </div>
      </form>
    </Modal>
  );
}
