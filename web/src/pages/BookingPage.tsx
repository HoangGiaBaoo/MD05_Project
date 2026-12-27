import { useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { bookAppointment, type Slot } from '../api/appointment';
import { newIdempotencyKey, type ApiError } from '../api/client';
import { listSpecialties, searchDoctors, type Doctor } from '../api/doctor';
import { getPatient } from '../api/patient';
import { useAuth } from '../auth';
import { SlotPicker } from '../components/SlotPicker';
import { ErrorNotice, Pager, SelectField, TextField } from '../components/ui';
import { formatDay, formatTime } from '../time';
import { useLoad } from '../useLoad';

/** Bệnh nhân đặt cho mình; lễ tân đặt hộ bằng ?patient=<id>, chọn ở trang Bệnh nhân. */
export function BookingPage() {
  const { user } = useAuth();
  const atDesk = user?.role === 'RECEPTIONIST';
  const patientId = useSearchParams()[0].get('patient') ?? undefined;
  const patient = useLoad(async () => (atDesk && patientId ? getPatient(patientId) : null), [atDesk, patientId]);
  const [doctor, setDoctor] = useState<Doctor | null>(null);

  if (atDesk && !patientId) {
    return (
      <>
        <header className="page-header"><h1>Đặt lịch khám</h1></header>
        <p className="notice">Chọn bệnh nhân trước, rồi bấm “Đặt lịch” ở dòng của người đó. <Link to="/patients">Mở danh sách bệnh nhân</Link></p>
      </>
    );
  }
  return (
    <>
      <header className="page-header">
        <h1>Đặt lịch khám</h1>
        {patient.data && <p>Đặt cho <strong>{patient.data.fullName}</strong></p>}
      </header>
      <ErrorNotice error={patient.error} />
      {doctor
        ? <TimeStep doctor={doctor} patientId={atDesk ? patientId : undefined} onBack={() => setDoctor(null)} />
        : <DoctorStep onChoose={setDoctor} />}
    </>
  );
}

function DoctorStep({ onChoose }: { onChoose: (doctor: Doctor) => void }) {
  const [specialtyId, setSpecialtyId] = useState('');
  const [keyword, setKeyword] = useState('');
  const [page, setPage] = useState(0);
  const specialties = useLoad(listSpecialties, []);
  const doctors = useLoad(() => searchDoctors(specialtyId, keyword, page), [specialtyId, keyword, page]);

  return (
    <>
      <div className="toolbar toolbar-start">
        <SelectField label="Chuyên khoa" value={specialtyId} onChange={(e) => { setSpecialtyId(e.target.value); setPage(0); }}>
          <option value="">Tất cả</option>
          {specialties.data?.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
        </SelectField>
        <TextField label="Tên bác sĩ" type="search" value={keyword} maxLength={120} onChange={(e) => { setKeyword(e.target.value); setPage(0); }} />
      </div>
      <ErrorNotice error={doctors.error} />
      {doctors.data?.items.length === 0 && <p className="empty">Không có bác sĩ nào khớp. Thử bỏ bớt điều kiện tìm.</p>}
      <ul className="doctor-list">
        {doctors.data?.items.map((d) => (
          <li key={d.id}>
            <div>
              <h2>{d.fullName}</h2>
              <p className="doctor-specialty">{d.specialty.name}</p>
              {d.description && <p>{d.description}</p>}
            </div>
            <button type="button" className="button" onClick={() => onChoose(d)}>Chọn giờ<span className="sr-only"> khám với {d.fullName}</span></button>
          </li>
        ))}
      </ul>
      <Pager data={doctors.data} onPage={setPage} />
    </>
  );
}

function TimeStep({ doctor, patientId, onBack }: { doctor: Doctor; patientId?: string; onBack: () => void }) {
  const navigate = useNavigate();
  const [slot, setSlot] = useState<Slot | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const [round, setRound] = useState(0);
  // Mã gắn với giờ khám: chọn giờ khác là ý định khác; gửi lại vì mất mạng thì vẫn mã cũ, nhận về đúng lịch đã đặt.
  const intent = useRef({ startAt: '', key: '' });

  const choose = (next: Slot | null) => {
    setSlot(next);
    setError(null);
  };

  const submit = async () => {
    if (!slot) return;
    if (intent.current.startAt !== slot.startAt) intent.current = { startAt: slot.startAt, key: newIdempotencyKey() };
    setBusy(true);
    setError(null);
    try {
      await bookAppointment({ doctorId: doctor.id, startAt: slot.startAt, patientId }, intent.current.key);
      const when = `${formatTime(slot.startAt)}, ${formatDay(slot.startAt)}`;
      const message = patientId ? `Đã đặt lịch lúc ${when}. Chọn ngày đó để xác nhận.` : `Đã gửi yêu cầu khám lúc ${when}. Lễ tân sẽ xác nhận.`;
      navigate('/appointments', { state: { message } });
    } catch (e) {
      const failure = e as ApiError;
      if (failure.code === 'SLOT_ALREADY_BOOKED' || failure.code === 'SLOT_NOT_AVAILABLE') {
        choose(null);
        setRound(round + 1);        // tải lại khung giờ, chỗ vừa mất không còn hiện nữa
      }
      setError(failure);
      setBusy(false);
    }
  };

  return (
    <section className="panel" aria-label="Chọn giờ khám">
      <div className="panel-head">
        <div>
          <h2>{doctor.fullName}</h2>
          <p className="doctor-specialty">{doctor.specialty.name}</p>
        </div>
        <button type="button" className="button-quiet" onClick={onBack}>Chọn bác sĩ khác</button>
      </div>
      <SlotPicker doctorId={doctor.id} value={slot} onChange={choose} round={round} />
      <ErrorNotice error={error} />
      <div className="panel-foot">
        <p>{slot ? <>Khám lúc <strong>{formatTime(slot.startAt)}</strong>, {formatDay(slot.startAt)}</> : 'Chưa chọn giờ khám'}</p>
        <button type="button" className="button" disabled={!slot || busy} onClick={submit}>{busy ? 'Đang đặt lịch…' : 'Đặt lịch'}</button>
      </div>
    </section>
  );
}
