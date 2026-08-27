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
  pendingMonthlyFee: number | null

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
