import { api, query, type Page } from './client';

export type Specialty = { id: string; code: string; name: string };
export type Doctor = { id: string; fullName: string; specialty: Specialty; description: string | null };
export type Shift = {
  id: string;
  doctorId: string;
  date: string;
  startAt: string;
  endAt: string;
  slotMinutes: number;
  status: 'OPEN' | 'CANCELLED';
};
export type DoctorInput = { fullName: string; specialtyId: string; description: string };
export type ShiftInput = { date: string; startTime: string; endTime: string; slotMinutes: number };

export const listSpecialties = () => api<Specialty[]>('GET', '/specialties');
export const createSpecialty = (input: { code: string; name: string }) => api<Specialty>('POST', '/specialties', input);
export const updateSpecialty = (id: string, input: { code: string; name: string }) => api<Specialty>('PUT', `/specialties/${id}`, input);
export const searchDoctors = (specialtyId: string, keyword: string, page: number) =>
  api<Page<Doctor>>('GET', `/doctors?${query({ specialtyId, keyword, page })}`);
export const createDoctor = (input: DoctorInput & { userId: string }) => api<Doctor>('POST', '/doctors', input);
export const updateDoctor = (id: string, input: DoctorInput) => api<Doctor>('PUT', `/doctors/${id}`, input);
export const listShifts = (doctorId: string) => api<Shift[]>('GET', `/doctors/${doctorId}/shifts`);
export const openShift = (doctorId: string, input: ShiftInput) => api<Shift>('POST', `/doctors/${doctorId}/shifts`, input);
export const cancelShift = (id: string) => api<Shift>('POST', `/shifts/${id}/cancel`);
