import { api, query, type Page } from './client';

export type AppointmentStatus = 'PENDING' | 'CONFIRMED' | 'COMPLETED' | 'CANCELLED' | 'NO_SHOW';
export type Slot = { startAt: string; endAt: string };
export type Appointment = Slot & {
  id: string;
  patientId: string;
  patientName: string;
  doctorId: string;
  doctorName: string;
  status: AppointmentStatus;
  cancelReason: string | null;
};

export const STATUS_LABEL: Record<AppointmentStatus, string> = {
  PENDING: 'Chờ xác nhận',
  CONFIRMED: 'Đã xác nhận',
  COMPLETED: 'Đã khám',
  CANCELLED: 'Đã hủy',
  NO_SHOW: 'Không đến',
};

export const availableSlots = (doctorId: string, date: string) =>
  api<Slot[]>('GET', `/appointments/available-slots?${query({ doctorId, date })}`);
export const bookAppointment = (input: { doctorId: string; startAt: string; patientId?: string }, idempotencyKey: string) =>
  api<Appointment>('POST', '/appointments', input, { 'Idempotency-Key': idempotencyKey });
export const searchAppointments = (filter: { status: string; from: string; to: string; page: number }) =>
  api<Page<Appointment>>('GET', `/appointments?${query(filter)}`);
export const confirmAppointment = (id: string) => api<Appointment>('POST', `/appointments/${id}/confirm`);
export const rescheduleAppointment = (id: string, startAt: string) => api<Appointment>('POST', `/appointments/${id}/reschedule`, { startAt });
export const cancelAppointment = (id: string, reason: string) => api<Appointment>('POST', `/appointments/${id}/cancel`, { reason });
export const markNoShow = (id: string) => api<Appointment>('POST', `/appointments/${id}/no-show`);

/**
 * Mã chống gửi lặp: một mã cho một ý định đặt lịch, gửi lại khi mất mạng thì dùng lại mã cũ.
 * Không dùng crypto.randomUUID(): trình duyệt chỉ cho gọi trên HTTPS, còn trang này chạy HTTP.
 */
export const newIdempotencyKey = () =>
  Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('');
