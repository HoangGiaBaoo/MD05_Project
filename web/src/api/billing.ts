import { api, query, type Page } from './client';

export type ServicePrice = { code: string; name: string; unitPrice: number };
export type InvoiceStatus = 'UNPAID' | 'PAID' | 'VOID';
export type Invoice = { id: string; patientName: string; appointmentAt: string; totalAmount: number; status: InvoiceStatus; createdAt: string };
export type InvoiceItem = ServicePrice & { quantity: number; amount: number };
export type InvoiceDetail = { invoice: Invoice; voidReason: string | null; items: InvoiceItem[] };

/** Tiền khám: billing-service tự thêm vào mọi hóa đơn, bác sĩ không phải chọn. */
export const CONSULTATION = 'CONSULTATION';

export const INVOICE_STATUS_LABEL: Record<InvoiceStatus, string> = { UNPAID: 'Chưa thanh toán', PAID: 'Đã thanh toán', VOID: 'Đã hủy' };

const money = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 });
export const formatAmount = (amount: number) => money.format(amount);
export const formatMoney = (amount: number) => `${formatAmount(amount)} đồng`;

export const listServicePrices = () => api<ServicePrice[]>('GET', '/service-prices');
export const createServicePrice = (input: ServicePrice) => api<ServicePrice>('POST', '/service-prices', input);
export const updateServicePrice = ({ code, ...input }: ServicePrice) => api<ServicePrice>('PUT', `/service-prices/${encodeURIComponent(code)}`, input);
export const searchInvoices = (status: string, page: number) => api<Page<Invoice>>('GET', `/invoices?${query({ status, page })}`);
export const getInvoice = (id: string) => api<InvoiceDetail>('GET', `/invoices/${id}`);
export const payInvoice = (id: string, idempotencyKey: string) =>
  api<InvoiceDetail>('POST', `/invoices/${id}/pay`, undefined, { 'Idempotency-Key': idempotencyKey });
export const voidInvoice = (id: string, reason: string) => api<InvoiceDetail>('POST', `/invoices/${id}/void`, { reason });
