import { useState } from 'react';
import { listServicePrices } from '../api/billing';
import * as examinations from '../api/examination';
import { useAuth } from '../auth';
import { ErrorNotice, Modal, Pager } from '../components/ui';
import { formatDay, formatTime } from '../time';
import { useLoad } from '../useLoad';

/** Bệnh nhân xem kết quả của mình, bác sĩ xem những lần mình đã khám. Không vai trò nào khác vào được (BR-12). */
export function ExaminationsPage() {
  const { user } = useAuth();
  const isPatient = user?.role === 'PATIENT';
  const [page, setPage] = useState(0);
  const [openId, setOpenId] = useState<string | null>(null);
  const list = useLoad(() => examinations.listExaminations(page), [page]);

  return (
    <>
      <header className="page-header"><h1>{isPatient ? 'Kết quả khám của tôi' : 'Kết quả đã ghi'}</h1></header>
      <ErrorNotice error={list.error} />
      {list.data?.items.length === 0 && (
        <p className="empty">{isPatient ? 'Chưa có kết quả nào. Kết quả hiện ở đây ngay sau khi bác sĩ ghi xong.' : 'Bạn chưa ghi kết quả nào. Mở Lịch hẹn, chọn lịch đã xác nhận để ghi.'}</p>
      )}
      {list.data && list.data.items.length > 0 && (
        <div className="table-scroll">
          <table>
            <thead><tr><th>Giờ khám</th><th>{isPatient ? 'Bác sĩ' : 'Bệnh nhân'}</th><th><span className="sr-only">Thao tác</span></th></tr></thead>
            <tbody>
              {list.data.items.map((e) => (
                <tr key={e.id}>
                  <td><strong className="when">{formatTime(e.appointmentAt)}</strong> {formatDay(e.appointmentAt)}</td>
                  <td>{isPatient ? e.doctorName : e.patientName}</td>
                  <td className="row-action"><button type="button" className="button-quiet" onClick={() => setOpenId(e.id)}>
                    Xem kết quả<span className="sr-only"> {formatTime(e.appointmentAt)} {formatDay(e.appointmentAt)}</span>
                  </button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pager data={list.data} onPage={setPage} />
      {openId && <ResultDialog id={openId} onClose={() => setOpenId(null)} />}
    </>
  );
}

function ResultDialog({ id, onClose }: { id: string; onClose: () => void }) {
  const result = useLoad(() => examinations.getExamination(id), [id]);
  // Chỉ để hiện tên dịch vụ thay cho mã. billing-service chết thì hiện mã, kết quả khám vẫn xem được.
  const prices = useLoad(listServicePrices, []);
  const nameOf = (code: string) => prices.data?.find((p) => p.code === code)?.name ?? code;
  const e = result.data;
  return (
    <Modal title="Kết quả khám" onClose={onClose} wide>
      <ErrorNotice error={result.error} />
      {e && (
        <>
          <p className="dialog-lead">{formatTime(e.examination.appointmentAt)}, {formatDay(e.examination.appointmentAt)}. {e.examination.patientName} khám với {e.examination.doctorName}.</p>
          <dl className="report">
            <dt>Triệu chứng</dt><dd>{e.symptoms}</dd>
            <dt>Chẩn đoán</dt><dd>{e.diagnosis}</dd>
            <dt>Kết luận</dt><dd>{e.conclusion}</dd>
            {e.items.length > 0 && (
              <>
                <dt>Dịch vụ đã làm</dt>
                <dd>{e.items.map((i) => (i.quantity > 1 ? `${nameOf(i.code)} (${i.quantity} lần)` : nameOf(i.code))).join(', ')}</dd>
              </>
            )}
          </dl>
        </>
      )}
      <div className="dialog-actions"><button type="button" className="button-quiet" onClick={onClose}>Đóng</button></div>
    </Modal>
  );
}
