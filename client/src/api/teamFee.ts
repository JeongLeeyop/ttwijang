import request from '@/utils/request';

export interface PrepareBillingAuthRequest {
  teamUid: string
}

export interface PrepareBillingAuthResponse {
  customerKey: string
  teamUid: string
  teamName: string
  monthlyFee: number
}

export function prepareBillingAuth(data: PrepareBillingAuthRequest) {
  return request({
    url: '/team-fee/billing/prepare',
    method: 'post',
    data,
  });
}

export interface ConfirmBillingAuthRequest {
  authKey: string
  customerKey: string
  teamUid: string
}

export interface ConfirmBillingAuthResponse {
  subscriptionUid: string
  teamMemberUid: string
  amount: number
}

export function confirmBillingAuth(data: ConfirmBillingAuthRequest) {
  return request({
    url: '/team-fee/billing/confirm',
    method: 'post',
    data,
  });
}
