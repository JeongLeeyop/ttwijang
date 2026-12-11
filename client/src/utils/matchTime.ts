/**
 * 경기가 끝나는 시각 = 경기 날짜 + 시작 시간 + 소요 시간(durationHours).
 * 소요 시간이 없으면 시작 시각, 시작 시간도 없으면 그날 23:59:59.
 *
 * 서버 상태(COMPLETED)는 운영진이 '경기종료'를 눌러야 바뀐다 — 정산이 그 상태를 기준으로 돌아서
 * 시간만 보고 자동으로 바꾸지 않는다. 사용자 화면의 "경기종료" 표시는 이 시각으로 판단한다(2026-12-11).
 */
export function getMatchEndTime(matchDate?: string, matchTime?: string, durationHours?: number | null): Date | null {
  if (!matchDate) return null;
  const [y, m, d] = String(matchDate).slice(0, 10).split('-').map(Number);
  if (!y || !m || !d) return null;
  const end = new Date(y, m - 1, d);
  const time = matchTime ? String(matchTime) : '';
  if (time.includes(':')) {
    const [hours, minutes] = time.split(':').map((v) => parseInt(v, 10) || 0);
    end.setHours(hours, minutes, 0, 0);
    if (durationHours && durationHours > 0) end.setHours(end.getHours() + durationHours);
  } else {
    end.setHours(23, 59, 59, 999);
  }
  return end;
}

export function isMatchEnded(matchDate?: string, matchTime?: string, durationHours?: number | null): boolean {
  const end = getMatchEndTime(matchDate, matchTime, durationHours);
  return !!end && end.getTime() <= Date.now();
}
