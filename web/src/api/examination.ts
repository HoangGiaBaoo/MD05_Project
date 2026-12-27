import { api, query, type Page } from './client';

export type Examination = {
  id: string;
  appointmentId: string;
  patientName: string;
  doctorName: string;
  appointmentAt: string;
  createdAt: string;
};
export type ServiceUsed = { code: string; quantity: number };
export type ExaminationDetail = { examination: Examination; symptoms: string; diagnosis: string; conclusion: string; items: ServiceUsed[] };
export type ExaminationInput = { appointmentId: string; symptoms: string; diagnosis: string; conclusion: string; items: ServiceUsed[] };

export const recordExamination = (input: ExaminationInput) => api<ExaminationDetail>('POST', '/examinations', input);
export const listExaminations = (page: number) => api<Page<Examination>>('GET', `/examinations?${query({ page })}`);
export const getExamination = (id: string) => api<ExaminationDetail>('GET', `/examinations/${id}`);
