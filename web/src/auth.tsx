import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import { ApiError, setSessionExpiredHandler, tokenStore } from './api/client';
import * as identity from './api/identity';

type Auth = {
  user: identity.User | null;
  /** Câu giải thích hiện ở trang đăng nhập, ví dụ khi hết phiên. */
  notice: string | null;
  login: (email: string, password: string) => Promise<void>;
  logout: () => void;
};

const AuthContext = createContext<Auth | null>(null);

export function useAuth() {
  const auth = useContext(AuthContext);
  if (!auth) throw new Error('useAuth phải nằm trong AuthProvider');
  return auth;
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<identity.User | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [restoring, setRestoring] = useState(() => tokenStore.get() !== null);

  useEffect(() => {
    setSessionExpiredHandler(() => {
      tokenStore.clear();
      setUser(null);
      setNotice('Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.');
    });
    if (!tokenStore.get()) return;
    // Tải lại trang: còn token thì hỏi server xem token còn dùng được không, không tự tin vào dữ liệu lưu ở trình duyệt.
    identity
      .getMe()
      .then(setUser)
      .catch((e: ApiError) => {
        if (e.status !== 401) setNotice(e.message);
      })
      .finally(() => setRestoring(false));
  }, []);

  const login = async (email: string, password: string) => {
    const result = await identity.login(email, password);
    tokenStore.set(result.accessToken);
    setNotice(null);
    setUser(result.user);
  };

  const logout = () => {
    tokenStore.clear();
    setNotice(null);
    setUser(null);
  };

  if (restoring) return <p className="page-loading">Đang tải…</p>;
  return <AuthContext.Provider value={{ user, notice, login, logout }}>{children}</AuthContext.Provider>;
}
