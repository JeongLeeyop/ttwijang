/**
 * 기능 on/off 플래그 — 백엔드 `features.*`(com.ttwijang.cms.config.FeatureFlags)와 값을 맞춰야 함.
 */

/**
 * 팀 가입비(1회성 일반결제) 노출 여부.
 *
 * ⚠️ 2026-09 현재 false — KG이니시스가 "일반결제와 포인트충전(환금성) 계약은 동시 진행 불가"라 안내해
 * 포인트충전 + 정기결제를 먼저 계약하기로 했기 때문. 미계약 결제수단이 사이트에 노출되면 심사에서
 * 문제가 되므로 기능 자체를 감춤(구현은 그대로 두고 노출만 차단).
 *
 * 금액 표시는 백엔드가 joinFee를 null로 내려서 자동으로 숨겨지지만, 아래처럼 서버 값과 무관한
 * 정적 UI는 이 플래그로 직접 가려야 함:
 *  - recruitmentCreate.vue : 가입비 입력란
 *  - serviceInfo.vue       : "팀 가입비 안내" 섹션
 *  - refundPolicy.vue      : "팀 가입비 환불" 섹션
 *
 * 일반결제 계약이 완료되면 백엔드 `features.join-fee-enabled`와 함께 true로 바꿀 것.
 */
export const JOIN_FEE_ENABLED = false;
