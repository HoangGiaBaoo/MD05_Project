import { useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes } from 'react';
import type { ApiError } from '../api/client';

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
