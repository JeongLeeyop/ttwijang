<template>
  <div class="legal-page">
    <div class="hero-section">
      <div class="hero-logo">🏢</div>
      <h1 class="hero-brand">사업자정보</h1>
      <p class="hero-tagline">뛰장 서비스 운영 사업자</p>
    </div>

    <div class="content-area">
      <section class="card-section">
        <table class="info-table">
          <tbody>
            <tr>
              <th>상호명</th>
              <td>리볼브</td>
            </tr>
            <tr>
              <th>대표자</th>
              <td>장규인</td>
            </tr>
            <tr>
              <th>사업자등록번호</th>
              <td>512-09-69577</td>
            </tr>
            <tr>
              <th>통신판매업신고번호</th>
              <td>2026-경남진주-0292</td>
            </tr>
            <tr>
              <th>사업장 주소</th>
              <td>경상남도 진주시 새평거로 30, 105동 301호(평거동, 엠코타운더프라하)</td>
            </tr>
            <tr>
              <th>고객센터</th>
              <td>010-8554-3951</td>
            </tr>
          </tbody>
        </table>
        <p class="info-note">
          서비스 이용 중 문의사항은 위 고객센터 연락처로 문의해 주세요.
        </p>
      </section>

      <div class="legal-links">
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

@Component({ name: 'BusinessInfoPage' })
export default class BusinessInfoPage extends Vue {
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
  padding: 20px 18px;
  margin-bottom: 14px;
  box-shadow: 0 2px 8px rgba(6,29,161,0.06);
}

.info-table {
  width: 100%;
  border-collapse: collapse;
}

.info-table th,
.info-table td {
  text-align: left;
  padding: 10px 4px;
  font-size: 13px;
  border-bottom: 1px solid #eef1fa;
  vertical-align: top;
}

.info-table th {
  width: 96px;
  color: #888;
  font-weight: 600;
  white-space: nowrap;
}

.info-table td {
  color: #222;
  font-weight: 600;
}

.info-table tr:last-child th,
.info-table tr:last-child td {
  border-bottom: none;
}

.info-note {
  margin-top: 14px;
  font-size: 12px;
  color: #999;
  line-height: 1.6;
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
