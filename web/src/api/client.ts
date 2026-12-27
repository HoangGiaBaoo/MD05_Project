// Mọi lời gọi API đi qua đây: gắn token, đổi lỗi về một kiểu, hết phiên thì đưa về trang đăng nhập.

export type FieldError = { field: string; message: string };

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly errors: FieldError[] = [],
    readonly correlationId?: string,
  ) {
    super(message);
  }

  /** Lỗi của từng ô nhập, để hiện ngay dưới ô đó. */
  field(name: string) {
    return this.errors.find((e) => e.field === name)?.message;
  }
}

export type Page<T> = { items: T[]; page: number; size: number; totalItems: number; totalPages: number };

/** Ghép query string, bỏ tham số trống. */
export const query = (params: Record<string, string | number | undefined>) =>
  new URLSearchParams(Object.entries(params).filter(([, v]) => v !== undefined && v !== '').map(([k, v]) => [k, String(v)])).toString();

// sessionStorage: đóng tab là hết phiên, hợp với máy dùng chung ở quầy.
const TOKEN_KEY = 'hospital.token';
export const tokenStore = {
  get: () => sessionStorage.getItem(TOKEN_KEY),
  set: (token: string) => sessionStorage.setItem(TOKEN_KEY, token),
  clear: () => sessionStorage.removeItem(TOKEN_KEY),
};

let onSessionExpired = () => {};
export const setSessionExpiredHandler = (handler: () => void) => {
  onSessionExpired = handler;
};

export async function api<T>(method: string, path: string, body?: unknown, headers: Record<string, string> = {}): Promise<T> {
  const token = tokenStore.get();
  let response: Response;
  try {
    response = await fetch(`/api/v1${path}`, {
      method,
      headers: {
        ...headers,
        ...(token && { Authorization: `Bearer ${token}` }),
        ...(body !== undefined && { 'Content-Type': 'application/json' }),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, 'NETWORK', 'Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại.');
  }

  const json = await response.json().catch(() => null);
  if (response.ok) return json?.data as T;

  // Đang có phiên mà nhận 401 nghĩa là token hết hạn; ở trang đăng nhập thì 401 là sai mật khẩu.
  if (response.status === 401 && token) onSessionExpired();
  throw new ApiError(
    response.status,
    json?.code ?? 'UNKNOWN',
    json?.message ?? 'Hệ thống tạm thời gián đoạn, vui lòng thử lại sau ít phút.',
    json?.errors ?? [],
    json?.correlationId ?? response.headers.get('X-Correlation-Id') ?? undefined,
  );
}

/**
 * Mã chống gửi lặp: một mã cho một ý định đặt lịch hay trả tiền, gửi lại khi mất mạng thì dùng lại mã cũ.
 * Không dùng crypto.randomUUID(): trình duyệt chỉ cho gọi trên HTTPS, còn trang này chạy HTTP.
 */
export const newIdempotencyKey = () =>
  Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('');
