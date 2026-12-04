import request from '@/utils/request';

export interface PrepareBillingAuthRequest {
  teamUid: string
}

export interface PrepareBillingAuthResponse {
  teamUid: string
  teamName: string
  monthlyFee: number

  mid: string
  orderId: string
  price: string
  goodName: string
  buyerName: string
  buyerEmail: string
  buyerTel: string
  timestamp: string
  hashData: string
  returnUrl: string
  clientIp: string
  url: string
  merchantRedirectData: string
  // 제공기간 JSON — {"period":"yyyyMMdd"}. 서버가 만든 값을 그대로 전송해야 함(아래 cardRegister.vue 주석 참고)
  customData: string
}

export interface BillingChargeResult {
  success: boolean
  message: string | null
  amount: number | null
  teamName: string | null
}

// 첫 달 청구 — 빌키 발급과 분리된 단계(이니시스 매뉴얼 요구사항). 결과 페이지에서 호출.
// 여러 번 호출돼도 이번 달 결제가 이미 있으면 재청구되지 않는다.
export function chargeFirstMonth() {
  return request({
    url: '/team-fee/billing/first-charge',
    method: 'post',
  });
}

export function prepareBillingAuth(data: PrepareBillingAuthRequest) {
  return request({
    url: '/team-fee/billing/prepare',
    method: 'post',
    data,
  });
}

// 가입비는 보유 캐시에서 차감 — 결제창 없이 이 요청 한 번으로 끝난다.
// (월 회비만 카드 정기결제. 2026-09에 가입비를 일반결제창 → 캐시 차감으로 전환)
// 잔액이 부족하면 서버가 400 "잔액이 부족합니다"로 응답한다.
export function payJoinFee(data: PrepareBillingAuthRequest) {
  return request({
    url: '/team-fee/join-fee/pay',
    method: 'post',
    data,
  });
}

export interface PaymentHistoryItem {
  period: string
  amount: number
  status: string
  paidDate: string | null
  failReason: string | null
}

export interface TeamFeeStatusResponse {
  paymentPending: boolean
  pendingTeamUid: string | null
  pendingTeamName: string | null
  pendingJoinFee: number | null
  pendingMonthlyFee: number | null

  joinFeeRequired: boolean
  monthlyFeeRequired: boolean
  // 카드는 등록됐는데 첫 달 청구만 남은 상태(구독 PENDING) — 카드 재등록이 아니라 결제 재시도로 유도
  firstChargePending: boolean

  teamUid: string | null
  subscriptionStatus: string | null
  teamName: string | null
  monthlyFee: number | null
  cardCompany: string | null
  cardNumberMasked: string | null
  billingDay: number | null
  subscribedDate: string | null

  recentPayments: PaymentHistoryItem[] | null
}

export function getMyFeeStatus() {
  return request({
    url: '/team-fee/status',
    method: 'get',
  });
}

export function cancelSubscription() {
  return request({
    url: '/team-fee/billing/cancel',
    method: 'post',
  });
}

// ── 운영자: 회비·회원 관리 (팀 설정) ──

export interface MemberFeeStatus {
  userUid: string
  userName: string | null
  profileImageUrl: string | null
  role: string
  status: string
  joinedDate: string | null
  /** 팀에 가입비가 없으면 null */
  joinFeePaid: boolean | null
  /** ACTIVE | PENDING | CANCELLED | NONE, 팀에 월 회비가 없으면 null */
  subscriptionStatus: string | null
  currentMonthPaid: boolean | null
  lastPaidDate: string | null
  lastPaidAmount: number | null
}

export interface MonthlyReportItem {
  stadiumName: string
  matchDate: string
  userName: string | null
  amount: number
  createdDate: string
  itemType: 'MATCH' | 'MONTHLY_FEE' | 'JOIN_FEE' | 'SPONSORSHIP'
}

export interface MonthlyReport {
  period: string
  totalAmount: number
  joinFeeAmount: number
  joinFeeCount: number
  monthlyFeeAmount: number
  monthlyFeeCount: number
  matchAmount: number
  matchCount: number
  sponsorshipAmount: number
  sponsorshipCount: number
  /** 정산 수수료율(%) · 수수료 · 송금 수수료 · 실지급액 — 정산서가 없으면(NONE) 현재 설정 기준 예상값 */
  feeRate: number | null
  feeAmount: number
  transferFee: number
  payoutAmount: number
  settlementDays: number
  /** NONE | PENDING | REQUESTING | REQUESTED | FAILED | COMPLETED */
  settlementStatus: string
  /** 이니시스 지급일 yyyyMMdd — 지급 요청 후에만 */
  payoutDate: string | null
  items: MonthlyReportItem[]
}

export const getMemberFeeStatus = (teamUid: string) => request({
  url: `/team-fee/${teamUid}/members`,
  method: 'get',
});

export const getMonthlyReport = (teamUid: string, period: string) => request({
  url: `/team-fee/${teamUid}/monthly`,
  method: 'get',
  params: { period },
});
