import { useEffect, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import type { ApiError } from '../api/client';
import { listNotifications, markRead, type Notification } from '../api/notification';
import type { LayoutContext } from '../components/Layout';
import { ErrorNotice, Pager } from '../components/ui';
import { formatDay, formatTime } from '../time';
import { useLoad } from '../useLoad';

/** Tên event quyết định bấm vào thì mở trang nào. */
const pageOf = (eventType: string) =>
  eventType.startsWith('invoice.') ? '/invoices' : eventType.startsWith('examination.') ? '/examinations' : '/appointments';

export function NotificationsPage() {
  const { unread, reloadUnread } = useOutletContext<LayoutContext>();
  const navigate = useNavigate();
  const [page, setPage] = useState(0);
  const [error, setError] = useState<ApiError | null>(null);
  const list = useLoad(() => listNotifications(page), [page]);
  useEffect(() => { if (list.data) void list.reload(); }, [unread]);      // con số ở menu vừa đổi thì danh sách cũng phải có thông báo mới

  const read = async (n: Notification) => {
    try {
      await markRead(n.id);
      setError(null);
      reloadUnread();
      await list.reload();
    } catch (e) {
      setError(e as ApiError);
    }
  };
  const open = (n: Notification) => {
    if (!n.read) void markRead(n.id).then(reloadUnread, () => {});     // chưa đánh dấu được thì vẫn mở trang, lần sau đánh dấu lại
    navigate(pageOf(n.eventType));
  };

  return (
    <>
      <header className="page-header"><h1>Thông báo</h1></header>
      <ErrorNotice error={error ?? list.error} />
      {list.data?.items.length === 0 && <p className="empty">Chưa có thông báo nào.</p>}
      <ul className="notifications">
        {list.data?.items.map((n) => (
          <li key={n.id} className={n.read ? undefined : 'unread'}>
            <div>
              <p>{!n.read && <span className="sr-only">Chưa đọc: </span>}{n.message}</p>
              <p className="field-hint">{formatTime(n.createdAt)}, {formatDay(n.createdAt)}</p>
            </div>
            <div className="header-actions">
              {!n.read && <button type="button" className="button-quiet" onClick={() => read(n)}>Đánh dấu đã đọc</button>}
              <button type="button" className="button-quiet" onClick={() => open(n)}>Xem</button>
            </div>
          </li>
        ))}
      </ul>
      <Pager data={list.data} onPage={setPage} />
    </>
  );
}
