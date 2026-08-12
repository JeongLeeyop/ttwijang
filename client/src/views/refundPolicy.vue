<template>
  <div class="legal-page">
    <div class="hero-section">
      <div class="hero-logo">💳</div>
      <h1 class="hero-brand">환불정책</h1>
      <p class="hero-tagline">캐시 및 참가비 환불 안내</p>
    </div>

    <div class="content-area">
      <section class="card-section">
        <h3 class="article-title">1. 캐시 충전 환불</h3>
        <p class="article-body">
          1. <strong>충전일로부터 7일 이내</strong>의 충전 건에 한해 환불 신청이 가능합니다. 마이페이지 >
          캐쉬 사용내역 > 환불 신청 메뉴에서 환불 대상 충전 내역을 선택해 신청할 수 있습니다.<br><br>
          2. 환불 신청 시 원래 결제하신 수단(카드, 가상계좌 등)으로 <strong>자동으로 환불</strong>되며,
          영업일 기준 1~3일 이내 처리됩니다.<br><br>
          3. 충전일로부터 7일이 경과한 충전 건은 환불 신청 대상에서 제외됩니다.<br><br>
          4. 이미 매치·리그 참가비 등으로 사용되어 잔액이 부족한 경우, 사용되지 않고 남은 금액 범위
          내에서만 환불 신청이 가능합니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">2. 매치 참가비 환불</h3>
        <p class="article-body">
          1. 매치 참가 신청을 취소하는 경우, 매치 시작일 기준 회사가 설정한 취소 가능 기한
          (기본 1일 전)까지 신청을 취소하면 결제한 참가비 전액이 캐시로 자동 환불됩니다.<br><br>
          2. 취소 가능 기한이 지난 후에는 참가 취소 및 환불이 제한될 수 있습니다.<br><br>
          3. 운영자(주최자)가 매치를 취소하는 경우, 참가 신청한 모든 회원에게 참가비 전액이
          자동으로 환불됩니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">3. 리그 경기 참가</h3>
        <p class="article-body">
          리그에 소속된 팀 회원이 개별 리그 경기에 참가 신청하는 것은 무료이며 별도의 참가비가
          부과되지 않으므로 환불 대상이 아닙니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">4. 리그 팀 참가비 환불</h3>
        <p class="article-body">
          1. 팀 단위로 리그에 참가 신청할 때 결제하는 리그 참가비는, 리그 시작(모집 마감) 전
          팀 참가를 취소하는 경우 전액 환불됩니다.<br><br>
          2. 리그 일정이 시작된 이후에는 팀 참가비 환불이 제한될 수 있으며, 세부 사항은
          고객센터로 문의해 주시기 바랍니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">5. 환불 처리 기간</h3>
        <p class="article-body">
          환불 요청이 접수되면 확인 후 영업일 기준 3~5일 이내 처리됩니다. 결제수단에 따라
          실제 반영 시점은 상이할 수 있습니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">6. 문의</h3>
        <p class="article-body">
          환불 관련 문의는 고객센터(010-8554-3951)로 연락해 주시기 바랍니다.
        </p>
      </section>

      <section class="card-section">
        <p class="article-effective">시행일: 2026년 7월 16일</p>
      </section>

      <div class="bottom-space"></div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';

@Component({ name: 'RefundPolicyPage' })
export default class RefundPolicyPage extends Vue {
  mounted(): void {
    const el = document.querySelector('.auth-layout') as HTMLElement | null;
    if (el) el.style.overflow = 'auto';
  }

  beforeDestroy(): void {
    const el = document.querySelector('.auth-layout') as HTMLElement | null;
    if (el) el.style.overflow = '';
  }
}
</script>

<style scoped>
.legal-page {
  background: #f4f6fb;
  max-width: 480px;
  margin: 0 auto;
  min-height: 100%;
}

.hero-section {
  background: linear-gradient(160deg, #061da1 0%, #0d2fd4 50%, #1e46f0 100%);
  padding: 60px 20px 32px;
  margin-top: 20px;
  text-align: center;
  color: #fff;
}

.hero-logo {
  font-size: 40px;
  margin-bottom: 8px;
}

.hero-brand {
  font-size: 26px;
  font-weight: 900;
  letter-spacing: -1px;
  margin: 0 0 6px;
}

.hero-tagline {
  font-size: 13px;
  font-weight: 600;
  color: rgba(255,255,255,0.75);
}

.content-area {
  padding: 16px;
}

.card-section {
  background: #fff;
  border-radius: 16px;
  padding: 18px;
  margin-bottom: 12px;
  box-shadow: 0 2px 8px rgba(6,29,161,0.06);
}

.article-title {
  font-size: 14px;
  font-weight: 800;
  color: #111;
  margin: 0 0 10px;
}

.article-body {
  font-size: 13px;
  color: #555;
  line-height: 1.8;
}

.article-effective {
  font-size: 12px;
  color: #999;
  text-align: center;
  margin: 0;
}

.bottom-space {
  height: 40px;
}
</style>
