/** "20:00:00" → "20:00" (서버 LocalTime이 초까지 내려옴). 다른 형식은 그대로 둔다 */
export const hhmm = (t?: string | null): string => {
  if (!t) return '';
  return /^\d{1,2}:\d{2}:\d{2}/.test(t) ? t.slice(0, t.indexOf(':') + 3) : t;
};
