import { useState, type FormEvent } from 'react';
import * as billing from '../api/billing';
import { formatMoney, type ServicePrice } from '../api/billing';
import type { ApiError } from '../api/client';
import { ErrorNotice, Modal, TextField } from '../components/ui';
import { useLoad } from '../useLoad';

export function PricesPage() {
  const list = useLoad(billing.listServicePrices, []);
  const [open, setOpen] = useState<ServicePrice | 'new' | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const close = () => setOpen(null);
  return (
    <>
      <header className="page-header">
        <h1>Bảng giá</h1>
        <button type="button" className="button" onClick={() => setOpen('new')}>Thêm dịch vụ</button>
      </header>
      <ErrorNotice error={list.error} />
      {message && <p className="notice notice-success" role="status">{message}</p>}
      {list.data && (
        <div className="table-scroll">
          <table>
            <thead><tr><th>Dịch vụ</th><th>Mã</th><th className="number">Đơn giá</th><th><span className="sr-only">Thao tác</span></th></tr></thead>
            <tbody>
              {list.data.map((p) => (
                <tr key={p.code}>
                  <td>{p.name}{p.code === billing.CONSULTATION && <span className="cell-note">Tự có trong mọi hóa đơn</span>}</td>
                  <td><code>{p.code}</code></td>
                  <td className="number">{formatMoney(p.unitPrice)}</td>
                  <td className="row-action"><button type="button" className="button-quiet" onClick={() => setOpen(p)}>Sửa<span className="sr-only"> {p.name}</span></button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {open && (
        <Modal title={open === 'new' ? 'Thêm dịch vụ' : `Sửa ${open.name}`} onClose={close}>
          <PriceForm price={open === 'new' ? null : open} onCancel={close} onSaved={(text) => { close(); setMessage(text); void list.reload(); }} />
        </Modal>
      )}
    </>
  );
}

function PriceForm({ price, onSaved, onCancel }: { price: ServicePrice | null; onSaved: (message: string) => void; onCancel: () => void }) {
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const input = {
      code: price?.code ?? String(form.get('code')).trim().toUpperCase(),
      name: String(form.get('name')).trim(),
      unitPrice: Number(form.get('unitPrice')),
    };
    setBusy(true);
    setError(null);
    try {
      await (price ? billing.updateServicePrice(input) : billing.createServicePrice(input));
      onSaved(price ? `Đã lưu giá ${input.name}. Hóa đơn đã lập giữ nguyên giá cũ.` : `Đã thêm ${input.name}.`);
    } catch (e) {
      setError(e as ApiError);
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit}>
      <ErrorNotice error={error?.errors.length ? null : error} />
      {!price && <TextField label="Mã" name="code" required maxLength={30} hint="Chữ không dấu, số và gạch dưới, ví dụ SIEU_AM. Không đổi được về sau." error={error?.field('code')} />}
      <TextField label="Tên dịch vụ" name="name" required maxLength={100} defaultValue={price?.name} error={error?.field('name')} />
      <TextField label="Đơn giá (đồng)" name="unitPrice" type="number" required min={1} max={999999999} step={1} defaultValue={price?.unitPrice}
        hint={price ? 'Chỉ áp dụng cho hóa đơn lập từ lúc này.' : undefined} error={error?.field('unitPrice')} />
      <div className="dialog-actions">
        <button type="button" className="button-quiet" onClick={onCancel}>Đóng</button>
        <button type="submit" className="button" disabled={busy}>{busy ? 'Đang lưu…' : 'Lưu'}</button>
      </div>
    </form>
  );
}
