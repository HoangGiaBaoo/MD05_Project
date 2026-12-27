import { api, query, type Page } from './client';

export type Notification = { id: string; eventType: string; message: string; createdAt: string; read: boolean };

export const listNotifications = (page: number) => api<Page<Notification>>('GET', `/notifications?${query({ page })}`);
export const countUnread = async () => (await api<Page<Notification>>('GET', '/notifications?unread=true&size=1')).totalItems;
export const markRead = (id: string) => api<Notification>('POST', `/notifications/${id}/read`);
