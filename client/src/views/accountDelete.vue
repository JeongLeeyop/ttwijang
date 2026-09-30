<template>
  <div class="legal-page">
    <div class="hero-section">
      <div class="hero-logo">⚽</div>
      <h1 class="hero-brand">계정 삭제 안내</h1>
      <p class="hero-tagline">뛰장(운영사: 리볼브) 회원 계정 및 데이터 삭제</p>
    </div>

    <!--
      Google Play "계정 삭제 요구사항" 대응 페이지 — 앱을 설치하지 않은 사람도 볼 수 있어야 하므로
      requiresAuth 없이 공개 라우트로 둔다. 삭제/보관 항목은 privacy.vue(3. 보유기간)와
      ClientUserService.withdraw() 실제 동작과 일치시켜야 함.
    -->
    <div class="content-area">
      <section class="card-section">
        <h3 class="article-title">1. 앱에서 직접 삭제하기</h3>
        <p class="article-body">
          1. 뛰장 앱(또는 웹 ttwijang.kr)에 로그인합니다.<br><br>
          2. 하단 메뉴의 <strong>마이페이지</strong>로 이동합니다.<br><br>
          3. 화면 맨 아래 <strong>회원 탈퇴</strong>를 누르고, 유의사항 확인 후 탈퇴를 완료합니다.<br><br>
          탈퇴가 완료되면 계정은 즉시 삭제되며 복구할 수 없습니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">2. 로그인할 수 없는 경우</h3>
        <p class="article-body">
          앱에 로그인할 수 없거나 앱을 이미 삭제한 경우 고객센터로 계정 삭제를 요청할 수 있습니다.<br><br>
          - 고객센터: <a class="contact-link" href="tel:010-8554-3951">010-8554-3951</a><br>
          - 요청 시 가입한 이메일(아이디) 또는 휴대폰 번호를 알려주세요.<br><br>
          본인 확인 후 영업일 기준 7일 이내에 계정을 삭제하고 결과를 안내해 드립니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">3. 삭제되는 데이터</h3>
        <p class="article-body">
          - 회원 정보(이름, 이메일(아이디), 휴대폰 번호, 프로필 등)<br>
          - 카카오·네이버 등 소셜 로그인 연결 정보<br>
          - 로그인 세션 및 푸시 알림 수신 정보<br>
          - 작성한 게시글<br>
          - 팀 소속 정보 및 보유 캐시(잔액)<br><br>
          매치·리그 참가 이력 등 서비스 이용 기록은 개인정보를 제외한 채 "탈퇴한 회원"으로 남습니다.
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">4. 보관되는 데이터 및 보관 기간</h3>
        <p class="article-body">
          관계 법령에 따라 아래 기록은 탈퇴 후에도 정해진 기간 동안 보관한 뒤 파기합니다.<br><br>
          - 계약 또는 청약철회 등에 관한 기록: 5년<br>
          - 대금결제 및 재화 등의 공급에 관한 기록: 5년<br>
          - 소비자의 불만 또는 분쟁처리에 관한 기록: 3년<br>
          (근거: 전자상거래 등에서의 소비자보호에 관한 법률)
        </p>
      </section>

      <section class="card-section">
        <h3 class="article-title">5. 탈퇴 전 확인해 주세요</h3>
        <p class="article-body">
          1. 보유한 캐시는 <strong>탈퇴 즉시 소멸되며 환불되지 않습니다.</strong> 탈퇴 전에 사용하거나
          <router-link class="contact-link" to="/refund-policy">환불정책</router-link>에 따라 환불을
          신청해 주세요.<br><br>
          2. 이용 중인 팀 월 회비 정기결제는 탈퇴 시 자동으로 해지됩니다.<br><br>
          3. 팀 운영자는 탈퇴할 수 없습니다. 팀 설정에서 운영자를 다른 멤버에게 위임한 뒤 탈퇴해 주세요.
        </p>
      </section>

      <div class="legal-links">
        <router-link to="/business-info">사업자정보</router-link>
        <span class="dot">·</span>
        <router-link to="/terms">이용약관</router-link>
        <span class="dot">·</span>
        <router-link to="/privacy">개인정보처리방침</router-link>
      </div>

      <div class="bottom-space"></div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component } from 'vue-property-decorator';

@Component({ name: 'AccountDeletePage' })
export default class AccountDeletePage extends Vue {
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

.contact-link {
  color: #061da1;
  font-weight: 700;
  text-decoration: none;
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
