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
