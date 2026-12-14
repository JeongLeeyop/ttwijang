/**
 * 경기 목록 공통 정렬 — "가까운 일정이 위"(2026-12 요청).
 * 1) 아직 시작 안 한 경기: 가까운 순(오름차순)
 * 2) 시작했거나 끝난 경기: 그 아래, 최근 순(내림차순)
 * 날짜를 알 수 없는 항목은 맨 아래.
 */

/** 경기 시작 시각(ms). 시간이 없으면 그날 00:00, 날짜가 없거나 잘못되면 NaN */
export const matchTimestamp = (date?: string | Date | null, time?: string | null): number => {
  if (!date) return NaN;
  if (date instanceof Date) return date.getTime();
  const [y, m, d] = date.slice(0, 10).split('-').map(Number);
  if (!y || !m || !d) return NaN;
  const [hh, mm] = (time || '00:00').split(':').map(Number);
  return new Date(y, m - 1, d, hh || 0, mm || 0).getTime();
};

export const byNearest = <T>(getTime: (item: T) => number, now: number = Date.now()) => (a: T, b: T): number => {
  const ta = getTime(a);
  const tb = getTime(b);
  const na = Number.isNaN(ta);
  const nb = Number.isNaN(tb);
  if (na || nb) return Number(na) - Number(nb);
  const fa = ta >= now;
  const fb = tb >= now;
  if (fa !== fb) return fa ? -1 : 1;
  return fa ? ta - tb : tb - ta;
};
