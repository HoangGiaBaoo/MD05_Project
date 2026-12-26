import { api, type Page } from './client';

export type Role = 'PATIENT' | 'DOCTOR' | 'RECEPTIONIST' | 'ADMIN';
export type UserStatus = 'ACTIVE' | 'LOCKED';
export type User = { id: string; email: string; fullName: string; role: Role; status: UserStatus; createdAt: string };

export const ROLE_LABEL: Record<Role, string> = {
  PATIENT: 'Bệnh nhân',
  DOCTOR: 'Bác sĩ',
  RECEPTIONIST: 'Lễ tân',
  ADMIN: 'Quản trị',
};

export const login = (email: string, password: string) =>
  api<{ accessToken: string; expiresAt: string; user: User }>('POST', '/auth/login', { email, password });
export const register = (input: { fullName: string; email: string; password: string }) => api<User>('POST', '/auth/register', input);
export const getMe = () => api<User>('GET', '/users/me');
export const listUsers = (role: Role | '', page: number, size = 20) =>
  api<Page<User>>('GET', `/users?${new URLSearchParams({ page: String(page), size: String(size), ...(role && { role }) })}`);
export const createUser = (input: { fullName: string; email: string; password: string; role: Role }) => api<User>('POST', '/users', input);
export const changeStatus = (id: string, status: UserStatus) => api<User>('PATCH', `/users/${id}/status`, { status });
