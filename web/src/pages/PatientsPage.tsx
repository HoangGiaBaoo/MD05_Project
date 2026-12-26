import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { createPatient, GENDER_LABEL, searchPatients, updatePatient, type Patient } from '../api/patient';
import { PatientForm } from '../components/PatientForm';
import { ErrorNotice, Modal, Pager, TextField } from '../components/ui';
import { useLoad } from '../useLoad';

const formatBirthday = (iso: string | null) => (iso ? iso.split('-').reverse().join('/') : 'Chưa có');

export function PatientsPage() {
  const [keyword, setKeyword] = useState('');
  const [page, setPage] = useState(0);
  const [message, setMessage] = useState<string | null>(null);
  const [editing, setEditing] = useState<Patient | 'new' | null>(null);
  const list = useLoad(() => searchPatients(keyword, page), [keyword, page]);

  // Tìm khi bấm nút, không tìm theo từng phím: mỗi phím là một request mang tên bệnh nhân.
  const search = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setKeyword(String(new FormData(event.currentTarget).get('keyword')).trim());
    setPage(0);
  };

  const saved = (text: string) => {
    setEditing(null);
    setMessage(text);
    void list.reload();
  };

  return (
    <>
      <header className="page-header">
        <h1>Bệnh nhân</h1>
        <button type="button" className="button" onClick={() => setEditing('new')}>Tạo hồ sơ</button>
      </header>
      <form className="toolbar toolbar-start" role="search" onSubmit={search}>
        <TextField label="Họ tên hoặc số điện thoại" name="keyword" type="search" maxLength={120} />
        <button type="submit" className="button-quiet">Tìm</button>
      </form>
      <ErrorNotice error={list.error} />
      {message && <p className="notice notice-success" role="status">{message}</p>}
      {list.data?.items.length === 0 && <p className="empty">Không tìm thấy hồ sơ nào. Kiểm tra lại chính tả, hoặc tạo hồ sơ mới.</p>}
      {list.data && list.data.items.length > 0 && (
        <div className="table-scroll">
          <table>
            <thead><tr><th>Họ tên</th><th>Ngày sinh</th><th>Giới tính</th><th>Điện thoại</th><th><span className="sr-only">Thao tác</span></th></tr></thead>
            <tbody>
              {list.data.items.map((p) => (
                <tr key={p.id}>
                  <td>{p.fullName}</td>
                  <td>{formatBirthday(p.dateOfBirth)}</td>
                  <td>{p.gender ? GENDER_LABEL[p.gender] : 'Chưa có'}</td>
                  <td>{p.phone ?? 'Chưa có'}</td>
                  <td className="row-action">
                    <Link to={`/book?patient=${p.id}`} className="button">Đặt lịch</Link>
                    <button type="button" className="button-quiet" onClick={() => setEditing(p)}>Sửa<span className="sr-only"> hồ sơ {p.fullName}</span></button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pager data={list.data} onPage={setPage} />

      {editing === 'new' && (
        <Modal title="Tạo hồ sơ bệnh nhân" onClose={() => setEditing(null)}>
          <PatientForm patient={null} submitLabel="Tạo hồ sơ" onCancel={() => setEditing(null)}
            save={async (input) => { await createPatient(input); saved(`Đã tạo hồ sơ ${input.fullName}.`); }} />
        </Modal>
      )}
      {editing && editing !== 'new' && (
        <Modal title="Sửa hồ sơ bệnh nhân" onClose={() => setEditing(null)}>
          <PatientForm patient={editing} submitLabel="Lưu thay đổi" onCancel={() => setEditing(null)}
            save={async (input) => { await updatePatient(editing.id, input); saved(`Đã lưu hồ sơ ${input.fullName}.`); }} />
        </Modal>
      )}
    </>
  );
}
