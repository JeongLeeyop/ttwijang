import request from '@/utils/request';

// 지갑 조회
export function getWallet() {
  return request({
    url: '/cash/wallet',
    method: 'get',
  });
}

// 캐시 충전
export interface ChargeRequest {
  amount: number
  paymentMethod?: string
  paymentReferenceId?: string
}

export function chargeCash(data: ChargeRequest) {
  return request({
    url: '/cash/charge',
    method: 'post',
    data,
  });
}

// 캐시 사용
export interface UseRequest {
  amount: number
  description?: string
  referenceUid?: string
}

export function useCash(data: UseRequest) {
  return request({
    url: '/cash/use',
    method: 'post',
    data,
  });
}

// 캐시 충전 환불 신청
export interface RefundRequest {
  transactionUids: string[]
  amount: number
}

export function requestCashRefund(data: RefundRequest) {
  return request({
    url: '/cash/refund',
    method: 'post',
    data,
  });
}

// 거래 내역 조회
export function getTransactions(params?: {
  page?: number
  size?: number
}) {
  return request({
    url: '/cash/transactions',
    method: 'get',
    params,
  });
}

// 기간별 거래 내역 조회
export function getTransactionsByDateRange(startDate: string, endDate: string, params?: {
  page?: number
  size?: number
}) {
  return request({
    url: '/cash/transactions/range',
    method: 'get',
    params: { startDate, endDate, ...params },
  });
}

// 팀 광고 신청하기
export interface SponsorshipRequest {
  teamUid: string
  sponsorshipType?: 'OWNER' | 'ONE_TIME' | 'REGULAR'
  amount: number
  message?: string
  bannerImageUrl?: string
}

export function sponsorTeam(data: SponsorshipRequest) {
  return request({
    url: '/cash/sponsorship',
    method: 'post',
    data,
  });
}

// 팀 광고 목록 조회
export function getTeamSponsorships(teamUid: string) {
  return request({
    url: `/cash/sponsorship/team/${teamUid}`,
    method: 'get',
  });
}

// 내 광고 목록 조회
export function getMySponsorships() {
  return request({
    url: '/cash/sponsorship/my',
    method: 'get',
  });
}

// 팀 광고 요약 조회
export function getTeamSponsorshipSummary(teamUid: string) {
  return request({
    url: `/cash/sponsorship/team/${teamUid}/summary`,
    method: 'get',
  });
}

// 타입 정의
export interface Wallet {
  uid: string
  userUid: string
  balance: number
  totalCharged: number
  totalUsed: number
  lastChargedDate?: string
}

export interface Transaction {
  uid: string
  walletUid: string
  transactionType: 'CHARGE' | 'USE' | 'REFUND' | 'EARN' | 'CANCEL' | 'EXPIRE' | 'TEAM_FEE' | 'TEAM_JOIN_FEE' | 'SETTLEMENT'
  /**
   * REFUND는 정반대 두 경우에 쓰이므로 이 값으로 구분해야 함 —
   * 'CHARGE_REFUND'는 캐시 충전 환불(잔액 감소), 그 외(MATCH/GUEST 등)는 취소 환급(잔액 증가).
   */
  referenceType?: string
  /** 실패한 거래(월 회비 자동결제 실패 등)도 기록으로 남으므로 성공 건과 구분해 표시해야 함 */
  status?: 'PENDING' | 'COMPLETED' | 'FAILED' | 'CANCELLED'
  /** 충전 환불 가능 여부 — 서버가 판단(7일 이내 · 미환불 · 그 충전 건을 쓰지 않음) */
  refundable?: boolean
  amount: number
  balanceAfter: number
  description?: string
  createdDate: string
}

export interface Sponsorship {
  uid: string
  teamUid: string
  teamName: string
  sponsorUid: string
  sponsorName?: string
  sponsorshipType: 'OWNER' | 'ONE_TIME' | 'REGULAR'
  amount?: number
  totalAmount?: number
  status: 'ACTIVE' | 'CANCELLED' | 'EXPIRED'
  message?: string
  createdDate: string
}

export interface TeamSponsorshipSummary {
  teamUid: string
  teamName: string
  ownerCount: number
  regularSponsorCount: number
  oneTimeSponsorCount: number
  totalSponsorshipAmount: number
}
