<template>
  <div class="pc-block">
    <img
      class="pc-block__logo"
      src="@/assets/images/logo-mark.svg"
      alt="뛰장"
    >
    <h1 class="pc-block__title">뛰장은 모바일에서 이용할 수 있어요</h1>
    <p class="pc-block__desc">
      휴대폰에서 앱을 설치하거나<br>
      휴대폰 브라우저로 <strong>ttwijang.kr</strong>에 접속해주세요.
    </p>
    <div class="pc-block__stores">
      <a
        class="pc-block__store"
        href="https://play.google.com/store/apps/details?id=kr.ttwijang.app"
        target="_blank"
        rel="noopener"
      >Google Play</a>
      <a
        class="pc-block__store"
        href="https://apps.apple.com/kr/app/%EB%9B%B0%EC%9E%A5-%ED%92%8B%EC%82%B4-%EB%A6%AC%EA%B7%B8-%EB%A7%A4%EC%B9%98/id6817580710"
        target="_blank"
        rel="noopener"
      >App Store</a>
    </div>
    <div class="pc-block__links">
      <router-link to="/terms">이용약관</router-link>
      <span>·</span>
      <router-link to="/privacy">개인정보처리방침</router-link>
      <span>·</span>
      <router-link to="/business-info">사업자 정보</router-link>
    </div>
  </div>
</template>

<script lang="ts">
import { Component, Vue } from 'vue-property-decorator';

@Component
export default class PcBlockNotice extends Vue {}
</script>

<style scoped>
.pc-block {
  min-height: calc(var(--vh, 1vh) * 100);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 28px;
  box-sizing: border-box;
  background: #fff;
  text-align: center;
}

.pc-block__logo {
  width: 88px;
  height: 88px;
  margin-bottom: 28px;
}

.pc-block__title {
  font-size: 22px;
  font-weight: 700;
  color: #1a1a1a;
  margin: 0 0 14px;
  word-break: keep-all;
}

.pc-block__desc {
  font-size: 16px;
  line-height: 1.6;
  color: #555;
  margin: 0 0 32px;
}

.pc-block__desc strong {
  color: #061da1;
}

.pc-block__stores {
  display: flex;
  gap: 10px;
  width: 100%;
  max-width: 340px;
  margin-bottom: 36px;
}

.pc-block__store {
  flex: 1;
  padding: 14px 0;
  border-radius: 10px;
  background: #061da1;
  color: #fff;
  font-size: 15px;
  font-weight: 600;
  text-decoration: none;
}

.pc-block__store:hover {
  background: #0a24a0;
}

.pc-block__links {
  display: flex;
  gap: 8px;
  font-size: 14px;
  color: #999;
}

.pc-block__links a {
  color: #888;
  text-decoration: none;
}
</style>
