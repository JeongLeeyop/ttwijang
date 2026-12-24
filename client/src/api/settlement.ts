import request from '@/utils/request';

/** 정산 수수료 — 서버 설정값(관리자가 변경 가능). 약관·안내 화면은 이 값을 표시하고 하드코딩하지 않는다 */
export interface FeePolicy {
  feeRate: number
  transferFee: number
}

export const getFeePolicy = () => request({ url: '/settlement/fee-policy', method: 'get' });
