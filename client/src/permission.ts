import router from '@/router';
import { Message } from 'element-ui';
import { Route } from 'vue-router';
import { UserModule } from '@/store/modules/user';
import { PermissionModule } from '@/store/modules/permission';
import settings from '@/settings';
import { getToken, getRefreshToken } from '@/utils/cookies';

const whiteList = ['/login', '/'];

const getPageTitle = (key: string) => {
  return `${settings.title}`;
};

// 앱 시작 시 저장된 토큰으로 자동로그인 처리
// - access token(쿠키 또는 localStorage)이 있으면 그대로 세션 복원
// - access token은 없지만 refresh token만 남아있는 경우(만료 후 재실행 등)에도
//   refresh 시도로 로그인 상태를 복원한다 — 카카오/네이버/이메일 로그인 모두
//   결국 동일한 저장 방식(쿠키 + localStorage)으로 귀결되므로 로그인 수단과 무관하게 동일하게 동작한다.
const initializeAuth = async () => {
  if (UserModule.isLogin) return;

  const jwttoken = getToken() || window.localStorage.getItem('jwttoken');
  const refreshToken = getRefreshToken();

  if (!jwttoken && !refreshToken) return;

  try {
    if (jwttoken) {
      await UserModule.LoadJwt(jwttoken);
    } else {
      await UserModule.RefreshAccessToken();
    }
  } catch (error) {
    console.error('Failed to restore session:', error);
  }
};

const authReady = initializeAuth();

router.beforeEach(async (to: Route, _: Route, next: any) => {
  await authReady;

  // 소셜 로그인 후 회원가입 미완료 사용자는 로그인 페이지로 강제 이동
  if (UserModule.isLogin && !UserModule.joinStatus) {
    if (to.name !== 'Login' && to.name !== 'Register') {
      next({ path: '/login' });
      return;
    }
    next();
    return;
  }

  const requiresAuth = to.matched.some((record) => record.meta && record.meta.requiresAuth);
  if (requiresAuth && !UserModule.isLogin) {
    // Message.warning('로그인이 필요한 페이지입니다.');
    next({ path: '/login', query: { redirect: to.fullPath } });
    return;
  }
  next();
});

router.afterEach((to: Route) => {
  // set page title
  document.title = getPageTitle(to.meta ? to.meta.title : null);
});
