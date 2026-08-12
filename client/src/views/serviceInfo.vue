<template>
  <div class="legal-page">
    <div class="hero-section">
      <div class="hero-logo">⚽</div>
      <h1 class="hero-brand">서비스 제공방법 및 제공기간</h1>
      <p class="hero-tagline">뛰장(운영사: 리볼브) 서비스 이용 안내</p>
    </div>

    <div class="content-area">
      <section class="card-section">
        <h3 class="article-title">1. 서비스 제공방법</h3>
        <p class="article-body">
          1. 뛰장은 모바일 앱 및 웹을 통해 전자적으로 제공되는 온라인 서비스입니다.<br><br>
          2. 회원가입 완료 즉시 팀 생성/가입, 매치 예약, 리그 참가, 게스트 모집 등 모든 서비스를
          이용할 수 있습니다.<br><br>
          3. 캐시 충전은 전자지급결제대행사(토스페이먼츠)를 통한 결제 승인 즉시 캐시 잔액에
          반영됩니다.<br><br>
          4. 매치·리그 참가 신청은 캐시 결제(차감) 완료 즉시 신청 처리가 완료됩니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">2. 서비스 제공기간</h3>
        <p class="article-body">
          1. 서비스는 회원가입일로부터 이용계약 해지(회원탈퇴)일까지 연중무휴 24시간 제공됨을
          원칙으로 합니다.<br><br>
          2. 다만 시스템 점검, 서버 증설 및 교체, 천재지변, 통신 장애 등 불가피한 사유가 있는 경우
          서비스 제공이 일시 중단될 수 있으며, 사전에 공지사항을 통해 안내합니다.<br><br>
          3. 충전한 캐시는 별도의 유효기간 없이 회원 탈퇴 전까지 계속 사용할 수 있습니다.<br><br>
          4. 회사의 사정으로 서비스를 종료하는 경우 종료일 30일 전까지 공지사항을 통해 사전 고지합니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">3. 팀 월 회비 정기결제 안내</h3>
        <p class="article-body">
          1. 월 회비가 설정된 팀에 가입 신청하면 전자지급결제대행사(토스페이먼츠)의 카드 정기결제(빌링)
          등록 화면으로 이동하며, 카드 등록과 동시에 첫 회비가 결제되고 가입 신청이 접수됩니다.<br><br>
          2. 이후 매월 카드 등록일과 같은 날짜에 등록된 카드로 회비가 자동 청구됩니다.<br><br>
          3. 회비 청구가 실패하면 재결제가 완료되기 전까지 해당 팀의 리그 경기 신청 등 서비스 이용이
          제한됩니다.<br><br>
          4. 정기결제로 청구된 회비는 각 팀 운영자에게 매월 정산되어 지급됩니다.
        </p>
      </section>

      <section class="card-section">
        <p class="article-effective">시행일: 2026년 7월 16일</p>
      </section>

      <div class="legal-links">
        <router-link to="/business-info">사업자정보</router-link>
        <span class="dot">·</span>
        <router-link to="/terms">이용약관</router-link>
        <span class="dot">·</span>
        <router-link to="/privacy">개인정보처리방침</router-link>
        <span class="dot">·</span>
        <router-link to="/refund-policy">환불정책</router-link>
      </div>

      <div class="bottom-space"></div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';

@Component({ name: 'ServiceInfoPage' })
export default class ServiceInfoPage extends Vue {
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
  font-size: 22px;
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

.legal-links {
  text-align: center;
  font-size: 12px;
  color: #888;
  padding: 8px 0 4px;
}

.legal-links a {
  color: #061da1;
  text-decoration: none;
  font-weight: 600;
}

.legal-links .dot {
  margin: 0 8px;
  color: #ccc;
}

.bottom-space {
  height: 40px;
}
</style>
