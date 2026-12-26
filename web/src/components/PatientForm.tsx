import { useState, type FormEvent } from 'react';
import type { ApiError } from '../api/client';
import { GENDER_LABEL, type Gender, type Patient, type PatientInput } from '../api/patient';
import { toIsoDay } from '../time';
import { ErrorNotice, SelectField, TextField } from './ui';

type Props = { patient: Patient | null; submitLabel: string; save: (input: PatientInput) => Promise<void>; onCancel?: () => void };

/** Hồ sơ hành chính: bệnh nhân tự sửa và lễ tân tạo tại quầy dùng chung. */
export function PatientForm({ patient, submitLabel, save, onCancel }: Props) {
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name) ?? '').trim();
    setBusy(true);
    setError(null);
    try {
      await save({
        fullName: text('fullName'),
        dateOfBirth: text('dateOfBirth'),
        gender: text('gender') as Gender,
        phone: text('phone'),
        address: text('address'),
      });
    } catch (e) {
      setError(e as ApiError);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit}>
      <ErrorNotice error={error?.errors.length ? null : error} />
      <TextField label="Họ tên" name="fullName" required maxLength={120} defaultValue={patient?.fullName} error={error?.field('fullName')} />
      <TextField label="Ngày sinh" name="dateOfBirth" type="date" required max={toIsoDay(new Date())} defaultValue={patient?.dateOfBirth ?? ''}
        error={error?.field('dateOfBirth')} />
      <SelectField label="Giới tính" name="gender" required defaultValue={patient?.gender ?? ''} error={error?.field('gender')}>
        <option value="" disabled>Chọn giới tính</option>
        {Object.entries(GENDER_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
      </SelectField>
      <TextField label="Số điện thoại" name="phone" type="tel" inputMode="numeric" required pattern="0[0-9]{9}" title="10 chữ số, bắt đầu bằng 0"
        defaultValue={patient?.phone ?? ''} error={error?.field('phone')} />
      <TextField label="Địa chỉ" name="address" maxLength={255} defaultValue={patient?.address ?? ''} error={error?.field('address')} />
      <div className="dialog-actions">
        {onCancel && <button type="button" className="button-quiet" onClick={onCancel}>Đóng</button>}
        <button type="submit" className="button" disabled={busy}>{busy ? 'Đang lưu…' : submitLabel}</button>
      </div>
    </form>
  );
}
