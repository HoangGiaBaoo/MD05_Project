import { useEffect, useId, useRef, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react';
import type { ApiError, Page } from '../api/client';

type FieldProps = { label: string; hint?: string; error?: string };

function Field({ id, label, hint, error, children }: FieldProps & { id: string; children: ReactNode }) {
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      {children}
      {error ? (
        <p className="field-error" id={`${id}-note`}>{error}</p>
      ) : (
        hint && <p className="field-hint" id={`${id}-note`}>{hint}</p>
      )}
    </div>
  );
}

export function TextField({ label, hint, error, ...input }: FieldProps & InputHTMLAttributes<HTMLInputElement>) {
  const id = useId();
  return (
    <Field id={id} label={label} hint={hint} error={error}>
      <input id={id} aria-invalid={!!error} aria-describedby={`${id}-note`} {...input} />
    </Field>
  );
}

export function SelectField({ label, hint, error, children, ...select }: FieldProps & SelectHTMLAttributes<HTMLSelectElement>) {
  const id = useId();
  return (
    <Field id={id} label={label} hint={hint} error={error}>
      <select id={id} aria-invalid={!!error} aria-describedby={`${id}-note`} {...select}>{children}</select>
    </Field>
  );
}

export function TextAreaField({ label, hint, error, ...textarea }: FieldProps & TextareaHTMLAttributes<HTMLTextAreaElement>) {
  const id = useId();
  return (
    <Field id={id} label={label} hint={hint} error={error}>
      <textarea id={id} aria-invalid={!!error} aria-describedby={`${id}-note`} {...textarea} />
    </Field>
  );
}

/** Hộp thoại: có mặt trong cây là đang mở, muốn đóng thì cha gỡ nó đi. Phím Esc do trình duyệt lo. */
/**
 * busy: đang chờ server trả lời thì không đóng được. Đóng sớm thì lỗi về muộn không còn chỗ hiện, người dùng tưởng đã xong;
 * còn thành công về muộn thì đóng nhầm hộp thoại vừa mở sau đó.
 */
export function Modal({ title, onClose, wide, busy, children }: {
  title: string; onClose: () => void; wide?: boolean; busy?: boolean; children: ReactNode;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const opener = useRef<HTMLElement | null>(null);
  const id = useId();
  useEffect(() => {
    if (!ref.current?.open) {
      opener.current = document.activeElement as HTMLElement | null;
      ref.current?.showModal();
    }
    return () => opener.current?.focus(); // người dùng bàn phím quay về đúng nút vừa bấm, không phải đi lại từ đầu trang
  }, []);
  return (
    <dialog ref={ref} className={wide ? 'dialog-wide' : undefined} aria-labelledby={id}
      onClose={() => (busy ? ref.current?.showModal() : onClose())}>
      <h2 id={id}>{title}</h2>
      {children}
    </dialog>
  );
}

export function Pager({ data, onPage }: { data: Page<unknown> | null; onPage: (page: number) => void }) {
  // Xử lý xong dòng cuối cùng của trang cuối thì trang đó không còn: lùi về trang cuối mới, không để người dùng kẹt ở trang rỗng.
  const lastPage = data ? Math.max(data.totalPages - 1, 0) : 0;
  const beyond = data !== null && data.page > lastPage;
  useEffect(() => {
    if (beyond) onPage(lastPage);
  }, [beyond, lastPage]);

  if (!data || data.totalPages <= 1) return null;
  return (
    <nav className="pager" aria-label="Phân trang">
      <button type="button" className="button-quiet" disabled={data.page === 0} onClick={() => onPage(data.page - 1)}>Trang trước</button>
      <span>Trang {data.page + 1} / {data.totalPages}</span>
      <button type="button" className="button-quiet" disabled={data.page + 1 >= data.totalPages} onClick={() => onPage(data.page + 1)}>Trang sau</button>
    </nav>
  );
}

/** Lỗi chung của form. Lỗi hệ thống kèm mã truy vết để tra log trong Kibana. */
export function ErrorNotice({ error }: { error: ApiError | null }) {
  if (!error) return null;
  return (
    <div className="notice notice-error" role="alert">
      <p>{error.message}</p>
      {error.status >= 500 && error.correlationId && <p className="trace">Mã truy vết: <code>{error.correlationId}</code></p>}
    </div>
  );
}
