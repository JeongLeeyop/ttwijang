import axios from 'axios';
import { Message } from 'element-ui';
import router from '@/router';
import { removeToken, removeRefreshToken, getRefreshToken } from '@/utils/cookies';
import { performTokenRefresh } from '@/utils/tokenRefresh';

/* eslint-disable */
const service = axios.create({
  baseURL: process.env.VUE_APP_BASE_API, // url = base url + request url
  timeout: 10000,
  // withCredentials: true // send cookies when cross-domain requests
});

// Request interceptor — attach JWT token
service.interceptors.request.use((config) => {
  const token = window.localStorage.getItem('jwttoken');
  if (token) {
    config.headers = config.headers || {};
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

let isRedirectingToLogin = false;

// 실패한 요청이 사용했던 토큰이 현재 저장된 토큰과 다르면, 그 사이 새 로그인(소셜 로그인 등)으로
// 세션이 이미 갱신된 것이다 — 이때는 오래된 요청의 401 실패로 새 세션을 지우면 안 된다.
const isStaleRequest = (config: any) => {
  const requestToken = config?.headers?.Authorization;
  const currentToken = window.localStorage.getItem('jwttoken');
  return !!requestToken && !!currentToken && requestToken !== `Bearer ${currentToken}`;
};

const handleUnauthorized = () => {
  if (isRedirectingToLogin) return;
  isRedirectingToLogin = true;

  removeToken();
  removeRefreshToken();
  window.localStorage.removeItem('jwttoken');

  const currentPath = router.currentRoute.fullPath;
  if (currentPath !== '/login') {
    Message.warning('로그인 세션이 만료되었습니다. 다시 로그인해주세요.');
    router.replace({ path: '/login', query: { redirect: currentPath } }).catch(() => {});
  }

  setTimeout(() => { isRedirectingToLogin = false; }, 1500);
};

// Response interceptors
service.interceptors.response.use(
  (response) => {
    const res = response.data;
    if (response.status !== 200) {
      return Promise.reject(new Error(res.message || 'Error'));
    }
    return response;
  },
  async (error) => {
    // 네트워크 오류/타임아웃 등 — error.response 없음
    if (!error.response) {
      return Promise.reject(error);
    }

    const { config, response } = error;
    // 예상치 못한 서버 오류(500대)는 내부 예외 문구(영문 스택 메시지 등)가 담길 수 있어 화면엔 안내 문구만 보인다(2026-12-04).
    // 사용자에게 보여줄 오류는 서버가 400/409로 보낸다(GlobalExceptionHandler).
    if (response && response.status >= 500 && response.data && typeof response.data === 'object') {
      response.data.message = '일시적인 오류가 발생했습니다. 잠시 후 다시 시도해주세요.';
    }

    // 요청을 보낸 이후 새 로그인으로 세션이 갱신됐다면, 이 401은 옛 토큰 때문일 뿐이므로 무시한다.
    if (response.status === 401 && isStaleRequest(config)) {
      return Promise.reject(error);
    }

    // 자동로그인: access token 만료(401) 시 refresh token으로 한 번만 재시도
    if (response.status === 401 && config && !config._retry && getRefreshToken()) {
      config._retry = true;
      try {
        const newAccessToken = await performTokenRefresh();
        config.headers = config.headers || {};
        config.headers.Authorization = `Bearer ${newAccessToken}`;
        return await service(config);
      } catch (refreshError) {
        handleUnauthorized();
        return Promise.reject(error);
      }
    }

    if (response.status === 401) {
      handleUnauthorized();
    }
    return Promise.reject(error);
  },
);

export default service;
