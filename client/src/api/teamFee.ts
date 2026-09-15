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

// 가입비는 정기결제(빌링)가 아니라 이니시스 일반결제창(PRO)으로 결제 — 응답은 P_ 접두사 파라미터
export interface PrepareJoinFeeResponse {
  P_MID: string
  P_OID: string
  P_AMT: string
  P_GOODS: string
  P_TIMESTAMP: string
  P_CHKFAKE: string
  P_NEXT_URL: string
  P_NOTI_URL: string
  P_CLOSE_URL: string
}

export function prepareJoinFeePayment(data: PrepareBillingAuthRequest) {
  return request({
    url: '/team-fee/join-fee/prepare',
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
