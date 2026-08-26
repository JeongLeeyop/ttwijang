import request from '@/utils/request';

// KG이니시스 INIpay PRO 결제창 호출에 필요한 파라미터 (manual.inicis.com/pay/pro.html)
export interface PrepareResponse {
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

export function preparePayment(data: { amount: number, orderName?: string }) {
  return request({
    url: '/client/payment/prepare',
    method: 'post',
    data,
  }) as Promise<{ data: PrepareResponse }>;
}
