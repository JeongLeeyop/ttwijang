<template>
  <div class="main" v-loading="loading">
    <div class="background-wave"></div>
    <div class="content-container">
      <div class="title-section">
        <router-link to="/">
          <h1 class="main-title">뛰장</h1>
        </router-link>
        <p class="sub-title">풋살도 이제는 리그로 재미있게 뛰장!</p>
      </div>

      <div class="login-form__snsbox">
        <div class="kakao" @click="kakaoLogin">
          <img src="~@/assets/images/kakao.png" alt="" >
          <p class="kakao-msg">카카오톡 로그인</p>
        </div>
        <div class="naver" @click="naverLogin">
          <img src="~@/assets/images/naver.png" alt="">
          <p class="naver-msg">네이버 로그인</p>
        </div>
        <div class="apple" @click="appleLogin">
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path fill="currentColor" d="M12.152 6.896c-.948 0-2.415-1.078-3.96-1.04-2.04.027-3.91 1.183-4.961 3.014-2.117 3.675-.546 9.103 1.519 12.09 1.013 1.454 2.208 3.09 3.792 3.039 1.52-.065 2.09-.987 3.935-.987 1.831 0 2.35.987 3.96.948 1.637-.026 2.676-1.48 3.676-2.948 1.156-1.688 1.636-3.325 1.662-3.415-.039-.013-3.182-1.221-3.22-4.857-.026-3.04 2.48-4.494 2.597-4.559-1.429-2.09-3.623-2.324-4.39-2.376-2-.156-3.675 1.09-4.61 1.09zM15.53 3.83c.843-1.012 1.4-2.427 1.245-3.83-1.207.052-2.662.805-3.532 1.818-.78.896-1.454 2.338-1.273 3.714 1.338.104 2.715-.688 3.559-1.701" />
          </svg>
          <p class="apple-msg">Apple로 로그인</p>
        </div>
        <div class="email" @click="emailLogin">
          <p class="email-msg">이메일 로그인</p>
        </div>
      </div>

      <div class="welcome-text">Welcome!</div>

      <div class="login-footer-links">
        <router-link to="/business-info">사업자정보</router-link>
        <span class="dot">·</span>
        <router-link to="/terms">이용약관</router-link>
        <span class="dot">·</span>
        <router-link to="/privacy">개인정보처리방침</router-link>
        <span class="dot">·</span>
        <router-link to="/refund-policy">환불정책</router-link>
        <span class="dot">·</span>
        <router-link to="/service-info">서비스 제공안내</router-link>
        <span class="dot">·</span>
        <router-link to="/account-delete">계정 삭제</router-link>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { Vue, Component, Watch } from 'vue-property-decorator';
import VueSlickCarousel from 'vue-slick-carousel';
import 'vue-slick-carousel/dist/vue-slick-carousel.css';
import 'vue-slick-carousel/dist/vue-slick-carousel-theme.css';
import { UserModule } from '@/store/modules/user';
import { getUserInfo } from '@/api/user';
import { storageKey } from '@/enums/localStorage';
import { isNativeApp } from '@/utils/nativeApp';

@Component({
  components: {
    VueSlickCarousel,
  },
})

export default class extends Vue {
  mounted() {
    UserModule.LogOut();
    window.addEventListener('flutterInAppWebViewPlatformReady', (event) => {
      (window as any).flutter_inappwebview.callHandler('fcmToken').then((result: any) => {
          this.fcmToken.token = result.fcmToken;
        });
    });
    this.loginProcess();
  }

  private fcmToken = {
		token: '',
	}

  private loading = false;

  private shopList: any = [];

  private stationList: any = [];

  private async loginSuccess() {
    try {
      const res = await getUserInfo();
      if (res.data.joinStatus) {
        this.$router.push({ name: 'Home' });
      } else {
        this.$router.push({ name: 'Register', query: { social: 'true' } });
      }
    } catch (e) {
      this.$router.push({ name: 'Register', query: { social: 'true' } });
    }
  }

  private kakaoLogin() {
    const clientId = process.env.VUE_APP_KAKAO_CLIENT_ID;
    const redirectUri = process.env.VUE_APP_KAKAO_REDIRECT_URL;
    const { Kakao } = window as any;
    // kakao.js는 defer로 불러오므로 아직 안 왔을 수 있음.
    // 주의: Kakao.Auth는 Kakao.init() 이후에야 생기므로 init 전에 Auth로 판단하면 안 됨
    if (!Kakao || typeof Kakao.init !== 'function') {
      this.$message.warning('카카오 로그인을 준비하고 있습니다. 잠시 후 다시 눌러주세요.');
      return;
    }
    if (!Kakao.isInitialized()) Kakao.init(clientId);
    if (!Kakao.Auth) {
      this.$message.error('카카오 로그인을 시작하지 못했습니다. 잠시 후 다시 시도해주세요.');
      return;
    }
    // 앱(웹뷰)에서는 카카오톡 간편로그인을 끔 — 카톡 앱으로 넘어가면 인증 후 redirectUri가
    // 카톡 인앱 브라우저에서 열려 뛰장 앱으로 돌아오지 않음(iOS·Android 공통. Android에서는 카톡
    // 브라우저 안의 뛰장 화면이 확대돼 보여서 앱 화면이 깨진 것처럼 보였음). 웹뷰 안에서 카카오계정 로그인으로 처리.
    Kakao.Auth.authorize({
      redirectUri,
      throughTalk: !isNativeApp(),
    });
  }

  private naverLogin() {
    const clientId = process.env.VUE_APP_NAVER_CLIENT_ID;
    const redirectUri = encodeURIComponent(`${window.location.origin}/login`);
    window.location.href = `https://nid.naver.com/oauth2.0/authorize?response_type=code&client_id=${clientId}&redirect_uri=${redirectUri}&state=state`;
  }

  private emailLogin() {
    this.$router.push({ name: 'EmailLogin' });
  }

  /**
   * iOS 앱: 네이티브 Apple 로그인 창(webview_screen.dart의 appleSignIn 핸들러) — 심사 가이드라인 4.8 대응.
   * 그 외(웹·안드로이드 앱): Apple 인증 페이지로 이동 → /login#code=...&id_token=... 로 복귀(loginProcess에서 처리).
   * scope를 요청하지 않아야 response_mode=fragment를 쓸 수 있음(이름·이메일은 회원가입 화면에서 따로 받음).
   */
  private async appleLogin() {
    if ((window as any).__TTWIJANG_NATIVE_APPLE__) {
      const result = await (window as any).flutter_inappwebview.callHandler('appleSignIn');
      if (!result || result.canceled) return;
      if (!result.idToken) {
        this.$message.error('Apple 로그인에 실패했습니다.');
        return;
      }
      this.appleLoginProcess(result.code, result.idToken);
      return;
    }
    const clientId = process.env.VUE_APP_APPLE_CLIENT_ID;
    const redirectUri = encodeURIComponent(`${window.location.origin}/login`);
    window.location.href = `https://appleid.apple.com/auth/authorize?response_type=code%20id_token&response_mode=fragment&client_id=${clientId}&redirect_uri=${redirectUri}`;
  }

  private async appleLoginProcess(code: string, idToken: string) {
    this.loading = true;
    try {
      await UserModule.AppleLogin({ code, idToken });
      this.loading = false;
      this.loginSuccess();
    } catch (e) {
      this.loading = false;
      this.$message.error('Apple 로그인에 실패했습니다.');
      this.$router.replace({ path: '/login' });
    }
  }

  /* eslint-disable */
  private async loginProcess() {
    // Apple 웹 로그인은 response_mode=fragment라 쿼리가 아닌 해시(#code=...&id_token=...)로 돌아옴
    const hash = new URLSearchParams(window.location.hash.substring(1));
    if (hash.get('id_token')) {
      const appleCode = hash.get('code') || '';
      const appleIdToken = hash.get('id_token') || '';
      window.history.replaceState(null, '', window.location.pathname);
      this.appleLoginProcess(appleCode, appleIdToken);
      return;
    }
    const { code, state, id_token } = (this.$route.query as any);
    if (code && state) {
      this.loading = true;
      try {
        await UserModule.NaverLogin(code);
        // 회원가입 페이지에서 이름/휴대폰 자동입력에 쓰이므로 완료를 기다린다
        await Promise.all([UserModule.NaverMe(), UserModule.NaverAccess()]);
        this.loading = false;
        this.loginSuccess();
      } catch (e) {
        this.loading = false;
        this.$router.replace({ path: '/login' });
      }
    } else if (code && id_token) {
      this.loading = true;
      try {
        await UserModule.AppleLogin({ code: code, idToken: id_token });
        this.loading = false;
        this.loginSuccess();
      } catch (e) {
        this.loading = false;
        this.$router.replace({ path: '/login' });
      }
    } else if (code) {
      this.loading = true;
      try {
        await UserModule.KakaoLogin(code);
        this.loading = false;
        this.loginSuccess();
      } catch (e) {
        this.loading = false;
        this.$router.replace({ path: '/login' });
      }
    }
  }
  /* eslint-enable */
}
</script>

<style scoped>
.login-footer-links {
  position: relative;
  z-index: 2;
  text-align: center;
  font-size: 15px;
  color: rgba(255, 255, 255, 0.6);
  padding: 16px 20px;
}

.login-footer-links a {
  color: rgba(255, 255, 255, 0.75);
  text-decoration: none;
}

.login-footer-links .dot {
  margin: 0 6px;
  color: rgba(255, 255, 255, 0.35);
}
</style>

<style scoped lang="scss">
@font-face {
    font-family: 'PartialSans';
    src: url('~@/assets/font/PartialSansKR-Regular.woff2') format('woff2');
    font-weight: normal;
    font-display: block;
}

.main {
  position: relative;
  width: 100%;
  min-height: calc(var(--vh, 1vh) * 100);
  display: flex;
  justify-content: center;
  align-items: center;
  background: linear-gradient(135deg, #061da1 0%, #374ab3 100%);
  overflow: hidden;

  .background-wave {
    position: absolute;
    top: 0;
    left: 0;
    width: 100%;
    height: 100%;
    z-index: 1;
    overflow: hidden;

    &::before {
      content: '';
      position: absolute;
      top: 0;
      left: 0;
      width: 200%;
      height: 100%;
      background-image: url('data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 100" preserveAspectRatio="none"><defs><linearGradient id="waveGradient" x1="0%" y1="0%" x2="100%" y2="0%"><stop offset="0%" style="stop-color:rgba(0,10,80,0.6);stop-opacity:1" /><stop offset="50%" style="stop-color:rgba(10,30,120,0.8);stop-opacity:1" /><stop offset="100%" style="stop-color:rgba(0,10,80,0.6);stop-opacity:1" /></linearGradient></defs><g><path d="M 140,-50 L 120,-40 L 105,-25 L 90,-5 Q 70,20 50,35 T 20,60 Q 10,75 0,90 L -10,105 L -20,125 L -20,150 L 0,150 L 15,135 L 30,115 Q 45,95 60,80 T 85,55 Q 95,40 110,20 L 125,0 L 135,-20 L 140,-35 Z" fill="url(%23waveGradient)" opacity="0.75"/><path d="M 145,-60 L 125,-48 L 108,-30 L 92,-8 Q 70,22 48,40 T 15,68 Q 5,82 -5,98 L -15,115 L -25,135 L -25,160 L -5,160 L 10,143 L 25,122 Q 42,100 60,83 T 88,56 Q 100,38 118,15 L 132,-5 L 142,-25 L 145,-42 Z" fill="url(%23waveGradient)" opacity="0.7"/><path d="M 150,-70 L 128,-55 L 110,-35 L 92,-10 Q 68,25 43,45 T 8,78 Q -3,93 -12,108 L -22,128 L -30,148 L -30,170 L -8,170 L 8,150 L 25,128 Q 43,105 63,86 T 92,58 Q 105,38 125,10 L 140,-12 L 148,-32 L 150,-50 Z" fill="url(%23waveGradient)" opacity="0.65"/><path d="M 155,-80 L 130,-62 L 112,-40 L 92,-12 Q 65,28 38,50 T 0,88 Q -10,103 -20,120 L -30,142 L -35,160 L -35,180 L -12,180 L 5,158 L 23,133 Q 43,108 65,88 T 95,58 Q 110,35 130,5 L 145,-18 L 152,-40 L 155,-58 Z" fill="url(%23waveGradient)" opacity="0.6"/><path d="M 160,-90 L 132,-68 L 113,-43 L 90,-13 Q 62,32 32,56 T -8,98 Q -18,115 -28,133 L -38,155 L -40,175 L -40,190 L -15,190 L 2,165 L 20,138 Q 42,110 67,90 T 98,58 Q 115,32 135,0 L 150,-25 L 157,-48 L 160,-68 Z" fill="url(%23waveGradient)" opacity="0.55"/></g><g transform="translate(100, 0)"><path d="M 140,-50 L 120,-40 L 105,-25 L 90,-5 Q 70,20 50,35 T 20,60 Q 10,75 0,90 L -10,105 L -20,125 L -20,150 L 0,150 L 15,135 L 30,115 Q 45,95 60,80 T 85,55 Q 95,40 110,20 L 125,0 L 135,-20 L 140,-35 Z" fill="url(%23waveGradient)" opacity="0.75"/><path d="M 145,-60 L 125,-48 L 108,-30 L 92,-8 Q 70,22 48,40 T 15,68 Q 5,82 -5,98 L -15,115 L -25,135 L -25,160 L -5,160 L 10,143 L 25,122 Q 42,100 60,83 T 88,56 Q 100,38 118,15 L 132,-5 L 142,-25 L 145,-42 Z" fill="url(%23waveGradient)" opacity="0.7"/><path d="M 150,-70 L 128,-55 L 110,-35 L 92,-10 Q 68,25 43,45 T 8,78 Q -3,93 -12,108 L -22,128 L -30,148 L -30,170 L -8,170 L 8,150 L 25,128 Q 43,105 63,86 T 92,58 Q 105,38 125,10 L 140,-12 L 148,-32 L 150,-50 Z" fill="url(%23waveGradient)" opacity="0.65"/><path d="M 155,-80 L 130,-62 L 112,-40 L 92,-12 Q 65,28 38,50 T 0,88 Q -10,103 -20,120 L -30,142 L -35,160 L -35,180 L -12,180 L 5,158 L 23,133 Q 43,108 65,88 T 95,58 Q 110,35 130,5 L 145,-18 L 152,-40 L 155,-58 Z" fill="url(%23waveGradient)" opacity="0.6"/><path d="M 160,-90 L 132,-68 L 113,-43 L 90,-13 Q 62,32 32,56 T -8,98 Q -18,115 -28,133 L -38,155 L -40,175 L -40,190 L -15,190 L 2,165 L 20,138 Q 42,110 67,90 T 98,58 Q 115,32 135,0 L 150,-25 L 157,-48 L 160,-68 Z" fill="url(%23waveGradient)" opacity="0.55"/></g></svg>');
      background-size: 100% 100%;
      background-repeat: repeat-x;
      animation: wave-slide 20s linear infinite;
    }
  }

  @keyframes wave-slide {
    0% {
      transform: translateX(0);
    }
    100% {
      transform: translateX(-50%);
    }
  }

  .content-container {
    position: relative;
    z-index: 2;
    display: flex;
    flex-direction: column;
    align-items: center;
    width: 100%;
    max-width: 400px;
    padding: 40px 20px;
    text-align: center;
  }

  .title-section {
    margin-bottom: 80px;
    cursor: default;
    .main-title {
      font-size: 85px;
      font-weight: 300;
      color: #ffffff;
      margin: 0 0 16px 0;
      letter-spacing: 2px;
      font-family: PartialSans;
    }

    .sub-title {
      font-size: 25px;
      color: #ffffff;
      margin: 0;
      line-height: 1.5;
      font-weight: 400;
    }
  }

  .login-form__snsbox {
    width: 100%;
    display: flex;
    flex-direction: column;
    gap: 16px;
    margin-bottom: 60px;

    .kakao,
    .naver,
    .apple,
    .email {
      width: 100%;
      padding: 16px;
      border-radius: 12px;
      display: flex;
      align-items: center;
      justify-content: center;
      cursor: pointer;
      transition: all 0.3s ease;
      border: none;
      font-weight: 600;
      font-size: 19px;

      img,
      svg {
        width: 24px;
        height: 24px;
        margin-right: 12px;
      }

      p {
        margin: 0;
      }
    }

    .kakao {
      background-color: #ffeb00;
      color: #000000;

      &:hover {
        opacity: 0.9;
        transform: translateY(-2px);
      }
    }

    .naver {
      background-color: #00c73c;
      color: #ffffff;

      &:hover {
        opacity: 0.9;
        transform: translateY(-2px);
      }
    }

    // Apple 휴먼 인터페이스 가이드라인: 검정 배경 + 흰 Apple 로고
    .apple {
      background-color: #000000;
      color: #ffffff;

      svg {
        width: 20px;
        height: 20px;
        margin-right: 8px;
      }

      &:hover {
        opacity: 0.9;
        transform: translateY(-2px);
      }
    }

    .email {
      background-color: #ffffff;
      color: #000000;

      &:hover {
        opacity: 0.9;
        transform: translateY(-2px);
      }
    }
  }

  .welcome-text {
    font-size: 26px;
    font-weight: 600;
    color: #ffffff;
    margin-top: auto;
    margin-bottom: 40px;
    cursor:default;
  }
}

@media (max-width: 768px) {
  .main {
    .content-container {
      padding: 30px 20px;
    }

    .main-title {
      font-size: 48px;
    }

    .sub-title {
      font-size: 16px;
    }
  }
}
</style>
