// Giờ khám luôn hiện theo giờ Việt Nam, kể cả khi máy người xem đặt múi giờ khác. Server trả giờ UTC.
const ZONE = 'Asia/Ho_Chi_Minh';
const format = (options: Intl.DateTimeFormatOptions, locale = 'vi-VN') => new Intl.DateTimeFormat(locale, { timeZone: ZONE, ...options });

const isoDay = format({}, 'en-CA');                    // en-CA in ra đúng dạng yyyy-MM-dd
const time = format({ hour: '2-digit', minute: '2-digit', hour12: false });
const day = format({ weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric' });
const weekday = format({ weekday: 'short' });
const dayMonth = format({ day: '2-digit', month: '2-digit' });

export const toIsoDay = (at: Date) => isoDay.format(at);
export const formatTime = (at: string) => time.format(new Date(at));
export const formatDay = (at: string) => day.format(new Date(at));
export const hourOf = (at: string) => Number(formatTime(at).slice(0, 2));
/** Ngày thứ n tính từ hôm nay. */
export const dayFromToday = (n: number) => {
  const at = new Date(Date.now() + n * 86_400_000);
  return { iso: toIsoDay(at), weekday: n === 0 ? 'Hôm nay' : weekday.format(at), dayMonth: dayMonth.format(at) };
};
