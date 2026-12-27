import { useState, type FormEvent } from 'react';
import * as billing from '../api/billing';
import { INVOICE_STATUS_LABEL, formatAmount, formatMoney, type InvoiceDetail } from '../api/billing';
import { newIdempotencyKey, type ApiError } from '../api/client';
import type { Role } from '../api/identity';
import { useAuth } from '../auth';
import { ErrorNotice, Modal, Pager, SelectField, TextField } from '../components/ui';
import { formatDay, formatTime } from '../time';
import { useLoad } from '../useLoad';

/** Bệnh nhân trả hóa đơn của mình, lễ tân thu tại quầy, quản trị chỉ xem và hủy. */
export function InvoicesPage() {
  const { user } = useAuth();
  const isPatient = user?.role === 'PATIENT';
  const [status, setStatus] = useState(isPatient ? '' : 'UNPAID');
  const [page, setPage] = useState(0);
  const [openId, setOpenId] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const list = useLoad(() => billing.searchInvoices(status, page), [status, page]);
  if (!user) return null;

  const done = (text: string) => {
    setOpenId(null);
    setMessage(text);
    void list.reload();
  };

  return (
    <>
      <header className="page-header"><h1>{isPatient ? 'Hóa đơn của tôi' : 'Hóa đơn'}</h1></header>
      <div className="toolbar toolbar-start">
        <SelectField label="Trạng thái" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}>
          <option value="">Tất cả</option>
          {Object.entries(INVOICE_STATUS_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </SelectField>
      </div>
      <ErrorNotice error={list.error} />
      {message && <p className="notice notice-success" role="status">{message}</p>}
      {list.data?.items.length === 0 && <p className="empty">Không có hóa đơn nào ở đây. Hóa đơn được lập tự động sau khi khám xong.</p>}
      {list.data && list.data.items.length > 0 && (
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                {!isPatient && <th>Bệnh nhân</th>}
                <th>Lần khám</th>
                <th className="number">Tổng tiền</th>
                <th>Trạng thái</th>
                <th><span className="sr-only">Thao tác</span></th>
              </tr>
            </thead>
            <tbody>
              {list.data.items.map((i) => (
                <tr key={i.id}>
                  {!isPatient && <td>{i.patientName}</td>}
                  <td><strong className="when">{formatTime(i.appointmentAt)}</strong> {formatDay(i.appointmentAt)}</td>
                  <td className="number">{formatMoney(i.totalAmount)}</td>
                  <td><span className={`status status-${i.status.toLowerCase()}`}>{INVOICE_STATUS_LABEL[i.status]}</span></td>
                  <td className="row-action"><button type="button" className="button-quiet" onClick={() => setOpenId(i.id)}>
                    Xem hóa đơn<span className="sr-only"> {i.patientName}, {formatTime(i.appointmentAt)} {formatDay(i.appointmentAt)}</span>
                  </button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pager data={list.data} onPage={setPage} />
      {openId && <InvoiceDialog id={openId} role={user.role} onClose={() => { setOpenId(null); void list.reload(); }} onDone={done} />}
    </>
  );
}

function InvoiceDialog({ id, role, onClose, onDone }: { id: string; role: Role; onClose: () => void; onDone: (message: string) => void }) {
  const detail = useLoad(() => billing.getInvoice(id), [id]);
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const [voiding, setVoiding] = useState(false);
  // Một mã cho cả lần mở hóa đơn này: rớt mạng bấm lại vẫn là cùng một ý định trả tiền.
  const [key] = useState(newIdempotencyKey);

  const run = async (action: () => Promise<InvoiceDetail>, text: (d: InvoiceDetail) => string) => {
    setBusy(true);
    setError(null);
    try {
      onDone(text(await action()));
    } catch (e) {
      setError(e as ApiError);
      setBusy(false);
      void detail.reload();               // thường là người khác vừa trả hoặc vừa hủy hóa đơn này
    }
  };

  const submitVoid = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const reason = String(new FormData(event.currentTarget).get('reason')).trim();
    void run(() => billing.voidInvoice(id, reason), (d) => `Đã hủy hóa đơn của ${d.invoice.patientName}.`);
  };

  const d = detail.data;
  const unpaid = d?.invoice.status === 'UNPAID';
  return (
    <Modal title="Hóa đơn" onClose={onClose} busy={busy} wide>
      {d && (
        <>
          <p className="dialog-lead">{d.invoice.patientName}, khám {formatTime(d.invoice.appointmentAt)}, {formatDay(d.invoice.appointmentAt)}</p>
          <div className="table-scroll">
            <table>
              <thead><tr><th>Dịch vụ</th><th className="number">Đơn giá</th><th className="number">Số lần</th><th className="number">Thành tiền</th></tr></thead>
              <tbody>
                {d.items.map((i) => (
                  <tr key={i.code}>
                    <td>{i.name}</td>
                    <td className="number">{formatAmount(i.unitPrice)}</td>
                    <td className="number">{i.quantity}</td>
                    <td className="number">{formatAmount(i.amount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="invoice-total"><span>Tổng cộng</span> <strong>{formatMoney(d.invoice.totalAmount)}</strong></p>
          <p className="invoice-status">
            <span className={`status status-${d.invoice.status.toLowerCase()}`}>{INVOICE_STATUS_LABEL[d.invoice.status]}</span>
            {d.voidReason && `. Lý do: ${d.voidReason}`}
          </p>
        </>
      )}
      {unpaid && role !== 'ADMIN' && <p className="field-hint">Thanh toán mô phỏng, không có tiền thật nào được chuyển.</p>}
      <ErrorNotice error={(error?.errors.length ? null : error) ?? detail.error} />
      {voiding && unpaid ? (
        <form onSubmit={submitVoid}>
          <TextField label="Lý do hủy hóa đơn" name="reason" required maxLength={200} autoFocus error={error?.field('reason')} />
          <div className="dialog-actions">
            <button type="button" className="button-quiet" disabled={busy} onClick={() => setVoiding(false)}>Không hủy nữa</button>
            <button type="submit" className="button button-danger" disabled={busy}>{busy ? 'Đang hủy…' : 'Hủy hóa đơn'}</button>
          </div>
        </form>
      ) : (
        <div className="dialog-actions">
          <button type="button" className="button-quiet" disabled={busy} onClick={onClose}>Đóng</button>
          {unpaid && role === 'ADMIN' && <button type="button" className="button button-danger" onClick={() => setVoiding(true)}>Hủy hóa đơn…</button>}
          {unpaid && role !== 'ADMIN' && (
            <button type="button" className="button" disabled={busy}
              onClick={() => run(() => billing.payInvoice(id, key), (paid) => `Đã thanh toán ${formatMoney(paid.invoice.totalAmount)}${role === 'PATIENT' ? '' : ` của ${paid.invoice.patientName}`}.`)}>
              {busy ? 'Đang xử lý…' : `${role === 'PATIENT' ? 'Thanh toán' : 'Thu'} ${formatMoney(d.invoice.totalAmount)}`}
            </button>
          )}
        </div>
      )}
    </Modal>
  );
}
