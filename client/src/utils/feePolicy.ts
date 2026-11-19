import { FeePolicy } from '@/api/settlement';

// 수수료는 관리자가 바꾸는 서버 설정값 — 화면에 숫자를 하드코딩하지 말고 이 함수로 표시할 것

/** "3.2%" — 못 불러왔으면 "회사가 정한 비율" */
export const feeRateLabel = (policy: FeePolicy | null): string => (
  policy && policy.feeRate != null ? `${Number(policy.feeRate)}%` : '회사가 정한 비율'
);

/** "500원" — 못 불러왔으면 "회사가 정한 금액" */
export const transferFeeLabel = (policy: FeePolicy | null): string => (
  policy && policy.transferFee != null ? `${Number(policy.transferFee).toLocaleString()}원` : '회사가 정한 금액'
);
