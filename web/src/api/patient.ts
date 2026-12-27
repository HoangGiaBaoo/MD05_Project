import { api, query, type Page } from './client';

export type Gender = 'MALE' | 'FEMALE' | 'OTHER';
export type PatientInput = { fullName: string; dateOfBirth: string; gender: Gender; phone: string; address: string };
export type Patient = {
  id: string;
  fullName: string;
  dateOfBirth: string | null;
  gender: Gender | null;
  phone: string | null;
  address: string | null;
};

export const GENDER_LABEL: Record<Gender, string> = { FEMALE: 'Nữ', MALE: 'Nam', OTHER: 'Khác' };

export const getMyProfile = () => api<Patient>('GET', '/patients/me');
export const updateMyProfile = (input: PatientInput) => api<Patient>('PUT', '/patients/me', input);
export const searchPatients = (keyword: string, page: number) => api<Page<Patient>>('GET', `/patients?${query({ keyword, page })}`);
export const getPatient = (id: string) => api<Patient>('GET', `/patients/${id}`);
export const createPatient = (input: PatientInput) => api<Patient>('POST', '/patients', input);
export const updatePatient = (id: string, input: PatientInput) => api<Patient>('PUT', `/patients/${id}`, input);
