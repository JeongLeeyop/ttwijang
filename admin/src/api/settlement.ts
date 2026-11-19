import request from '@/utils/request';

export function getSettlementConfig() {
  return request({ url: '/admin/settlement/config', method: 'get' });
}

export function updateSettlementConfig(data: {
  settlementDays?: number
  autoSettleEnabled?: boolean
  autoSettleDay?: number
  autoPayoutEnabled?: boolean
  description?: string
}) {
  return request({ url: '/admin/settlement/config', method: 'put', data });
}

export function getMonthlySummary(period: string) {
  return request({ url: '/admin/settlement/monthly', method: 'get', params: { period } });
}

export function getModalItems(teamUid: string, period: string) {
  return request({ url: `/admin/settlement/monthly/${teamUid}/items`, method: 'get', params: { period } });
}

// itemType: MATCH | MONTHLY_FEE | JOIN_FEE | SPONSORSHIP (생략 시 전체)
// orderBy: DATE_DESC(기본) | DATE_ASC | AMOUNT_DESC | AMOUNT_ASC
export function getDetailItems(params: {
  teamName?: string
  startDate: string
  endDate: string
  itemType?: string
  orderBy?: string
  page?: number
  size?: number
}) {
  return request({ url: '/admin/settlement/items', method: 'get', params });
}

export function getItemStats(params: { teamName?: string, startDate: string, endDate: string }) {
  return request({ url: '/admin/settlement/items/stats', method: 'get', params });
}

export function getSettlementHistory(params: { page?: number, size?: number }) {
  return request({ url: '/admin/settlement/history', method: 'get', params });
}

export function createSettlement(data: { teamUid: string, period: string }) {
  return request({ url: '/admin/settlement', method: 'post', data });
}

// 수동 이체 완료 (관리자가 은행에서 직접 이체한 경우)
export function completeSettlement(uid: string, data: { adminNote?: string }) {
  return request({ url: `/admin/settlement/${uid}/complete`, method: 'put', data });
}

// 정산서 취소 (대기/실패만) — 담긴 건은 다음 정산서로 이월
export function cancelSettlement(uid: string) {
  return request({ url: `/admin/settlement/${uid}`, method: 'delete' });
}

// 월 정산서 일괄 생성 (+ withPayout이면 서브몰 등록 팀은 이니시스 지급 요청까지)
export function runMonthlyBatch(period: string, withPayout: boolean) {
  return request({
    url: '/admin/settlement/batch', method: 'post', params: { period, requestPayout: withPayout }, timeout: 120000,
  });
}

// ── 이니시스 지급대행 ──
// 외부 API를 거치므로 기본 5초 timeout보다 길게 — 응답 전에 화면이 끊겨도 서버는 계속 처리한다
const PAYOUT_TIMEOUT = 60000;

export function requestPayout(uid: string, data: { payoutDate?: string, adminNote?: string }) {
  return request({
    url: `/admin/settlement/${uid}/payout`, method: 'post', data, timeout: PAYOUT_TIMEOUT,
  });
}

export function cancelPayout(uid: string) {
  return request({ url: `/admin/settlement/${uid}/payout/cancel`, method: 'post', timeout: PAYOUT_TIMEOUT });
}

export function markPayoutFailed(uid: string, force: boolean, adminNote?: string) {
  return request({
    url: `/admin/settlement/${uid}/payout/mark-failed`,
    method: 'post',
    params: { force },
    data: { adminNote },
    timeout: PAYOUT_TIMEOUT,
  });
}

export function syncPayoutResults() {
  return request({ url: '/admin/settlement/payout/sync', method: 'post', timeout: PAYOUT_TIMEOUT });
}

export function getPayoutBalance() {
  return request({ url: '/admin/settlement/payout/balance', method: 'get', timeout: PAYOUT_TIMEOUT });
}

export function getPayoutAccount(teamUid: string) {
  return request({ url: `/admin/settlement/payout-account/${teamUid}`, method: 'get' });
}

export function savePayoutAccount(teamUid: string, data: any) {
  return request({
    url: `/admin/settlement/payout-account/${teamUid}`, method: 'put', data, timeout: PAYOUT_TIMEOUT,
  });
}

export function getAmlStatus(teamUid: string) {
  return request({ url: `/admin/settlement/payout-account/${teamUid}/aml`, method: 'get', timeout: PAYOUT_TIMEOUT });
}
