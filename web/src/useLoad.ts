import { useCallback, useEffect, useRef, useState } from 'react';
import type { ApiError } from './api/client';

/**
 * Tải dữ liệu, tải lại khi deps đổi. Hai chuyện dễ sai khi người dùng bấm nhanh hơn mạng:
 * - câu trả lời đến muộn của lần tải trước bị bỏ, không ghi đè dữ liệu mới;
 * - reload() luôn tải theo bộ lọc đang hiện, kể cả khi được gọi từ một thao tác bắt đầu lúc bộ lọc còn khác.
 */
export function useLoad<T>(load: () => Promise<T>, deps: unknown[]) {
  const [state, setState] = useState<{ data: T | null; error: ApiError | null }>({ data: null, error: null });
  const turn = useRef(0);
  const current = useRef(load);
  current.current = load;

  const reload = useCallback(async () => {
    const mine = ++turn.current;
    try {
      const data = await current.current();
      if (mine === turn.current) setState({ data, error: null });
    } catch (e) {
      if (mine === turn.current) setState((old) => ({ data: old.data, error: e as ApiError }));
    }
  }, []);

  useEffect(() => {
    setState({ data: null, error: null });
    void reload();
  }, deps);

  return { ...state, reload };
}
